package com.lazynotes.shared.search

import com.lazynotes.shared.notes.NoteQuery
import com.lazynotes.shared.notes.NoteSearchRepository
import com.lazynotes.shared.notes.TagRepository
import com.lazynotes.shared.tags.TagItem
import com.lazynotes.shared.tags.TagSession
import com.lazynotes.shared.timeline.NoteTag
import com.lazynotes.shared.timeline.TimelineClock
import kotlin.time.Clock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 每个检索页独立持有，主线程调用。切换条件时撤销旧查询，退出时关闭。 */
class SearchStore internal constructor(
    parent: CoroutineScope,
    private val repository: suspend () -> NoteSearchRepository,
    tags: suspend () -> TagRepository,
    private val calendar: SearchCalendar,
    initialTagId: String?,
    now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val mapping: CoroutineDispatcher = Dispatchers.Default,
) {
    private val session = TagSession(parent, tags)
    private val mutable = MutableStateFlow(SearchState(selectedIds = listOfNotNull(initialTagId)))
    /** 可重复订阅，原生页面自行取消收集。 */
    val state = mutable.asStateFlow()
    private val current get() = mutable.value
    private val clock = TimelineClock(session.scope, now, calendar.calendarAt, ::refreshDates)
    /** 最近一次有效日期对应的查询范围，非法输入不覆盖它。 */
    private var bounds = Bounds()
    /** 切换条件时取消旧结果订阅，标签订阅由 TagSession 独立维护。 */
    private var observation: Job? = null
    /** 发布结果和错误前核对序号，忽略取消后迟到的回调。 */
    private var generation = 0L

    init {
        query(current)
        session.observe(::receiveTags)
    }

    private fun receiveTags(tags: List<TagItem>?) {
        if (tags == null) {
            mutable.value = current.copy(tagsFailed = true)
            return
        }
        val ids = tags.mapTo(mutableSetOf()) { it.id }
        val selected = current.selectedIds.filter { it in ids }
        val next = current.copy(tags = tags, tagsFailed = false)
        if (selected == current.selectedIds) mutable.value = next
        else query(next.copy(selectedIds = selected, removedTag = true))
    }

    /** 每次输入按正文子串检索。 */
    fun updateKeyword(keyword: String) {
        if (current.keyword != keyword) query(current.copy(keyword = keyword))
    }

    /** 按稳定 ID 多选，选择后退出未分类。 */
    fun toggleTag(id: String) {
        if (current.tags.none { it.id == id }) return
        val old = current.selectedIds
        query(current.copy(selectedIds = if (id in old) old - id else old + id, untagged = false))
    }

    /** 切换未分类时清空标签集合。 */
    fun toggleUntagged() = query(current.copy(untagged = !current.untagged, selectedIds = emptyList()))

    /** 提交日期选择，缺失或倒置时保持原来的查询。 */
    fun setDates(period: SearchPeriod, start: SearchDay?, end: SearchDay?) {
        val dates = if (period == SearchPeriod.Custom) SearchDates(period, start, end) else SearchDates(period)
        applyDates(dates)
    }

    private fun applyDates(dates: SearchDates) {
        if (!session.scope.isActive) return
        val next = calendar.bounds(dates, clock.calendar)
        if (next == null) {
            mutable.value = current.copy(invalidDates = true)
            return
        }
        val updated = current.copy(dates = dates, invalidDates = false)
        if (next == bounds) mutable.value = updated else {
            bounds = next
            query(updated)
        }
    }

    /** 清除关键词、日期与全部标签条件。 */
    fun reset() {
        bounds = Bounds()
        query(SearchState(tags = current.tags, tagsFailed = current.tagsFailed))
    }

    /** 确认已提示失效标签。 */
    fun dismissRemovedTag() {
        if (session.scope.isActive) mutable.value = current.copy(removedTag = false)
    }

    /** 同条件重试保留上次成功结果。 */
    fun retryRead() {
        if (!session.scope.isActive) return
        if (current.tagsFailed) session.observe(::receiveTags)
        if (current.readFailed) query(current, retain = true)
    }

    /** 从后台恢复或系统时区变化时重新计算本地日界。 */
    fun refreshTime() {
        if (!session.scope.isActive) return
        clock.refresh()
        refreshDates()
    }

    private fun refreshDates() {
        // 午夜刷新已生效条件时，未完成的日期输入仍应提示纠正。
        val invalid = current.invalidDates
        applyDates(current.dates)
        if (invalid) mutable.value = current.copy(invalidDates = true)
    }

    private fun query(next: SearchState, retain: Boolean = false) {
        if (!session.scope.isActive) return
        val request = ++generation
        observation?.cancel()
        val criteria = NoteQuery(next.keyword, bounds.from, bounds.until, next.selectedIds.toSet(), next.untagged)
        mutable.value = next.copy(results = if (retain) next.results else emptyList(), loading = true, readFailed = false)
        observation = session.scope.launch {
            try {
                repository().search(criteria).collect { notes ->
                    // 大列表转换不占用主线程，完成后仍需核对条件是否有效。
                    val results = withContext(mapping) {
                        notes.map { note ->
                            ensureActive()
                            SearchResult(note.id, note.body, note.createdAtMs, note.tags.map { NoteTag(it.id, it.name) })
                        }
                    }
                    if (isActive && request == generation) {
                        mutable.value = current.copy(results = results, loading = false, readFailed = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (isActive && request == generation) mutable.value = current.copy(loading = false, readFailed = true)
            }
        }
    }

    /** 停止查询、标签观察与午夜任务。 */
    fun close() = session.close()
}

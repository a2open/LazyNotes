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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlin.time.Duration.Companion.milliseconds
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

private const val KEYWORD_DEBOUNCE_MS = 250L

/** 每个检索页独立持有，主线程调用。切换条件时撤销旧查询，退出时关闭。 */
@KNExportClass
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
    internal val scope get() = session.scope
    private val mutable = MutableStateFlow(SearchState(selectedIds = listOfNotNull(initialTagId)))

    /** 可重复订阅，原生页面自行取消收集。 */
    val state = mutable.asStateFlow()

    /** 当前最新不可变快照。 */
    @KNExportField
    val snapshot: SearchState get() = mutable.value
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
        // 标签订阅失败由 TagSession 回调 null；保留现有筛选条件与结果，仅置失败态供独立重试。
        if (tags == null) {
            mutable.value = current.copy(tagsFailed = true)
            return
        }
        val ids = tags.mapTo(mutableSetOf()) { it.id }
        // 剔除已被删除或自动清理的已选标签，避免按失效 ID 继续筛选。
        val selected = current.selectedIds.filter { it in ids }
        val next = current.copy(availableTags = tags, tagsFailed = false)
        // 选中 ID 未变化（如仅改名、计数变化或新增标签）时只刷新候选列表，不中断当前结果订阅。
        if (selected == current.selectedIds) mutable.value = next
        else query(next.copy(selectedIds = selected))
    }

    /** 关键词立即回显，连续输入停止 250 毫秒后检索，清空时立即恢复结果。 */
    @KNExportFunction
    fun updateKeyword(keyword: String) {
        if (current.keyword == keyword) return
        query(current.copy(keyword = keyword), debounce = keyword.isNotEmpty())
    }

    /** 按稳定 ID 多选，选择后退出未分类。 */
    @KNExportFunction
    fun toggleTag(id: String) {
        if (current.availableTags.none { it.id == id }) return
        val old = current.selectedIds
        query(current.copy(selectedIds = if (id in old) old - id else old + id, untagged = false))
    }

    /** 切换未分类时清空标签集合。 */
    @KNExportFunction
    fun toggleUntagged() =
        query(current.copy(untagged = !current.untagged, selectedIds = emptyList()))

    /** 提交日期选择，缺失或倒置时保持原来的查询。 */
    @KNExportFunction
    fun setDates(period: SearchPeriod, start: SearchDay?, end: SearchDay?) {
        val dates =
            if (period == SearchPeriod.Custom) SearchDates(period, start, end) else SearchDates(
                period
            )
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
    @KNExportFunction
    fun reset() {
        bounds = Bounds()
        // 只重置筛选条件，保留上次成功展示的列表或空态。
        query(
            current.copy(
                keyword = "", dates = SearchDates(), invalidDates = false,
                selectedIds = emptyList(), untagged = false,
            )
        )
    }

    /** 只恢复失败的标签或结果订阅，重试期间保留上次成功的结果。 */
    @KNExportFunction
    fun retryRead() {
        if (!session.scope.isActive) return
        if (current.tagsFailed) session.observe(::receiveTags)
        if (current.readFailed) query(current)
    }

    /** 页面恢复时按当前本地日历校准日期筛选，并重新安排午夜刷新。 */
    @KNExportFunction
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

    private fun query(next: SearchState, debounce: Boolean = false) {
        if (!session.scope.isActive) return
        val request = ++generation
        observation?.cancel()
        val criteria = NoteQuery(
            next.keyword,
            bounds.from,
            bounds.until,
            next.selectedIds.toSet(),
            next.untagged
        )
        mutable.value = next.copy(loading = true, readFailed = false)
        // 延迟与结果订阅共用一个任务，切换筛选条件或关闭页面时一并取消。
        observation = flow {
            if (debounce) delay(KEYWORD_DEBOUNCE_MS.milliseconds)
            emitAll(repository().search(criteria))
        }
            .map { notes ->
                // 大列表转换不占用主线程，完成后仍需核对条件是否有效。
                withContext(mapping) {
                    notes.map { note ->
                        ensureActive()
                        val tags = buildList(note.tags.size) {
                            note.tags.forEach { add(NoteTag(it.id, it.name)) }
                        }
                        SearchResult(note.id, note.body, note.createdAtMs, tags)
                    }
                }
            }
            .catch {
                if (currentCoroutineContext().isActive && request == generation) {
                    mutable.value = current.copy(loading = false, readFailed = true)
                }
            }
            .onEach { results ->
                if (currentCoroutineContext().isActive && request == generation) {
                    mutable.value = current.copy(
                        results = results,
                        loading = false,
                        readFailed = false,
                        hasLoaded = true
                    )
                }
            }
            .launchIn(session.scope)
    }

    /** 停止查询、标签观察与午夜任务。 */
    @KNExportFunction
    fun close() = session.close()
}

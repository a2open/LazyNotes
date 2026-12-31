@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.search

import com.lazynotes.shared.ViewState
import com.lazynotes.shared.notes.*
import com.lazynotes.shared.tags.FakeTags
import com.lazynotes.shared.timeline.LocalStamp
import com.lazynotes.shared.timeline.TimelineCalendar
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlin.test.*

private const val DAY = 86_400_000L

private class Queries : NoteSearchRepository {
    val calls = mutableListOf<NoteQuery>()
    var active = 0
    var fail = false
    val late = CompletableDeferred<Unit>()
    override fun search(query: NoteQuery) = flow {
        calls.add(query)
        active++
        try {
            if (query.keyword == "旧") {
                // 模拟取消后才返回的旧数据库异常。
                withContext(NonCancellable) { late.await() }
                error("旧请求")
            }
            check(!fail)
            emit(
                if (query.keyword == "无匹配") emptyList() else listOf(
                    Note(
                        "n",
                        query.keyword,
                        1
                    )
                )
            )
            awaitCancellation()
        } finally {
            active--
        }
    }
}

private class SearchFixture(val scope: TestScope) {
    val queries = Queries()
    val tags = FakeTags()
    var offset = 0L
    val calendar = SearchCalendar(
        { now ->
            val start = (now + offset).floorDiv(DAY) * DAY - offset
            TimelineCalendar(start, start + DAY) { LocalStamp(2026, 1, 1, 0, 0) }
        },
        { (it.day - 1) * DAY - offset }
    )
    val store = SearchStore(
        scope.backgroundScope, { queries }, { tags }, calendar, "a",
        { scope.testScheduler.currentTime }, StandardTestDispatcher(scope.testScheduler)
    )
    val current get() = store.state.value
    fun last(): NoteQuery {
        scope.runCurrent()
        return queries.calls.last()
    }
}

class SearchStoreTest {
    // ST04：仅按 ID 追踪改名，失效标签移出条件并提示。
    @Test
    fun filters() = runTest {
        with(SearchFixture(this)) {
            assertEquals(setOf("a"), last().tagIds)
            store.toggleTag("b")
            assertEquals(setOf("a", "b"), last().tagIds)
            store.toggleUntagged()
            assertTrue(last().untagged)
            assertTrue(current.selectedIds.isEmpty())
            store.toggleTag("b")
            assertFalse(last().untagged)
            tags.items.value = listOf(TagCount("b", "新名称", 2))
            runCurrent()
            assertEquals("新名称", current.availableTags.single().name)
            assertEquals(listOf("b"), current.selectedIds)
            tags.items.value = emptyList()
            assertTrue(last().tagIds.isEmpty())
            store.updateKeyword("关键词")
            store.reset()
            assertEquals(NoteQuery(), last())
            store.close()
        }
    }

    // S01：预选与追加标签取交集，时区变化只更新日界，不丢关键词和标签。
    @Test
    fun combinedFiltersSurviveTimeZoneChange() = runTest {
        with(SearchFixture(this)) {
            last()
            store.toggleTag("b")
            store.updateKeyword("设计")
            store.setDates(SearchPeriod.Custom, SearchDay(2026, 1, 1), SearchDay(2026, 1, 2))
            val query = NoteQuery("设计", 0L, 2 * DAY, setOf("a", "b"))
            assertEquals(query, last())
            offset = 3_600_000L
            store.refreshTime()
            assertEquals(query.copy(fromMs = -offset, untilMs = 2 * DAY - offset), last())
            store.toggleUntagged()
            assertEquals(NoteQuery("设计", -offset, 2 * DAY - offset, untagged = true), last())
            store.reset()
            assertEquals(NoteQuery(), last())
            store.close()
        }
    }

    // 连续输入立即回显并取消旧订阅，只在最后一次输入满 250 毫秒后访问仓储。
    @Test
    fun debounceKeyword() = runTest {
        with(SearchFixture(this)) {
            assertEquals(ViewState.Loading, current.viewState)
            runCurrent()
            val previous = current.results
            val initial = queries.calls.size
            store.updateKeyword("笔")
            advanceTimeBy(200)
            assertEquals(0, queries.active)
            store.updateKeyword("笔记")
            assertEquals("笔记", current.keyword)
            assertTrue(current.loading)
            assertSame(previous, current.results)
            assertEquals(ViewState.Success, current.viewState)
            assertFalse(current.canSelectResult)
            advanceTimeBy(249)
            store.updateKeyword("笔记")
            runCurrent()
            assertEquals(initial, queries.calls.size)
            advanceTimeBy(1)
            assertEquals("笔记", last().keyword)
            assertEquals(initial + 1, queries.calls.size)
            assertEquals("笔记", current.results.single().body)
            assertTrue(current.canSelectResult)
            store.close()
        }
    }

    // 日期、标签与重置连续打断查询时，保留原列表直到最后一次查询完成。
    @Test
    fun keepResultsUntilResetCompletes() = runTest {
        with(SearchFixture(this)) {
            store.updateKeyword("笔记")
            advanceTimeBy(250)
            runCurrent()
            val previous = current.results
            assertEquals("笔记", previous.single().body)
            store.toggleUntagged()
            assertSame(previous, current.results)
            store.setDates(SearchPeriod.Today, null, null)
            assertSame(previous, current.results)
            store.reset()
            assertTrue(current.keyword.isEmpty())
            assertFalse(current.untagged)
            assertEquals(SearchPeriod.All, current.dates.period)
            assertEquals(ViewState.Success, current.viewState)
            assertFalse(current.canSelectResult)
            assertSame(previous, current.results)
            assertEquals(NoteQuery(), last())
            assertTrue(current.canSelectResult)
            assertEquals("", current.results.single().body)
            store.close()
        }
    }

    // 零匹配也属于成功结果。刷新中保留空态，读取失败时不能把错误当作零匹配。
    @Test
    fun keepEmptyUntilNextResult() = runTest {
        with(SearchFixture(this)) {
            store.updateKeyword("无匹配")
            advanceTimeBy(250)
            runCurrent()
            assertTrue(current.isEmpty)
            assertTrue(current.hasLoaded)
            store.updateKeyword("新")
            assertTrue(current.loading)
            assertFalse(current.isEmpty)
            assertEquals(ViewState.Empty, current.viewState)
            queries.fail = true
            store.reset()
            assertEquals(ViewState.Empty, current.viewState)
            runCurrent()
            assertEquals(ViewState.Failure, current.viewState)
            assertFalse(current.showReadErrorBanner)
            queries.fail = false
            store.retryRead()
            assertEquals(ViewState.Empty, current.viewState)
            runCurrent()
            assertEquals(ViewState.Success, current.viewState)
            store.close()
        }
    }

    // 立即操作应使用最新关键词，等待中的旧任务不能在重置或关闭后再次发起查询。
    @Test
    fun interruptPendingKeyword() = runTest {
        with(SearchFixture(this)) {
            runCurrent()
            val initial = queries.calls.size
            store.updateKeyword("标签")
            store.toggleUntagged()
            assertEquals(NoteQuery(keyword = "标签", untagged = true), last())
            store.updateKeyword("日期")
            store.setDates(SearchPeriod.Today, null, null)
            assertEquals("日期", last().keyword)
            assertEquals(DAY, last().untilMs)
            store.updateKeyword("待清空")
            store.updateKeyword("")
            assertEquals("", last().keyword)
            store.updateKeyword("待重置")
            store.reset()
            assertEquals(NoteQuery(), last())
            advanceTimeBy(300)
            assertEquals(initial + 4, queries.calls.size)
            store.updateKeyword("关闭")
            runCurrent()
            store.close()
            advanceTimeBy(300)
            assertEquals(initial + 4, queries.calls.size)
            assertEquals(0, queries.active)
        }
    }

    // ST05、ST08：旧失败不能覆盖新结果，读取失败可重试，关闭后没有有效订阅。
    @Test
    fun staleQueryAndRetry() = runTest {
        with(SearchFixture(this)) {
            store.updateKeyword("旧")
            advanceTimeBy(250)
            runCurrent()
            store.updateKeyword("新")
            advanceTimeBy(250)
            runCurrent()
            queries.late.complete(Unit)
            runCurrent()
            assertFalse(current.readFailed)
            assertEquals("新", current.results.single().body)
            queries.fail = true
            store.updateKeyword("失败")
            advanceTimeBy(250)
            runCurrent()
            assertTrue(current.readFailed)
            assertFalse(current.isEmpty)
            assertEquals("新", current.results.single().body)
            assertTrue(current.showReadErrorBanner)
            assertFalse(current.canSelectResult)
            assertEquals(ViewState.Success, current.viewState)
            queries.fail = false
            store.retryRead()
            assertEquals("新", current.results.single().body)
            assertFalse(current.showReadErrorBanner)
            assertFalse(current.canSelectResult)
            runCurrent()
            assertTrue(current.canSelectResult)
            assertEquals("失败", current.results.single().body)
            assertEquals(1, queries.active)
            store.close()
            runCurrent()
            assertEquals(0, queries.active)
            assertEquals(0, tags.items.subscriptionCount.value)
        }
    }

    // ST06：逆序或未填全时保留旧条件，跨午夜与时区变化重新计算有效区间。
    @Test
    fun dates() = runTest {
        with(SearchFixture(this)) {
            for ((period, days) in listOf(
                SearchPeriod.Today to 1,
                SearchPeriod.LastWeek to 7,
                SearchPeriod.LastMonth to 30
            )) {
                store.setDates(period, null, null)
                assertEquals((1 - days) * DAY, last().fromMs)
                assertEquals(DAY, last().untilMs)
            }
            advanceTimeBy(DAY)
            assertEquals(2 * DAY, last().untilMs)
            val first = SearchDay(2026, 1, 1)
            store.setDates(SearchPeriod.Custom, first, first)
            assertEquals(DAY, last().untilMs)
            val count = queries.calls.size
            store.setDates(SearchPeriod.Custom, first, null)
            assertTrue(current.invalidDates)
            store.setDates(SearchPeriod.Custom, first.copy(day = 2), first)
            runCurrent()
            assertEquals(count, queries.calls.size)
            assertTrue(current.invalidDates)
            offset = 3600000
            store.refreshTime()
            assertEquals(-offset, last().fromMs)
            assertTrue(current.invalidDates)
            store.close()
        }
    }
}

@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.search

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
            emit(listOf(Note("n", query.keyword, 1)))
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
    val calendar = SearchCalendar({ now ->
        val start = (now + offset).floorDiv(DAY) * DAY - offset
        TimelineCalendar(start, start + DAY) { LocalStamp(2026, 1, 1, 0, 0) }
    }, { (it.day - 1) * DAY - offset })
    val store = SearchStore(scope.backgroundScope, { queries }, { tags }, calendar, "a",
        { scope.testScheduler.currentTime }, StandardTestDispatcher(scope.testScheduler))
    val current get() = store.state.value
    fun last(): NoteQuery {
        scope.runCurrent()
        return queries.calls.last()
    }
}

class SearchStoreTest {
    // ST04：仅按 ID 追踪改名，失效标签移出条件并提示。
    @Test fun filters() = runTest {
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
            assertEquals("新名称", current.tags.single().name)
            assertEquals(listOf("b"), current.selectedIds)
            tags.items.value = emptyList()
            assertTrue(last().tagIds.isEmpty())
            assertTrue(current.removedTag)
            store.updateKeyword("关键词")
            store.reset()
            assertEquals(NoteQuery(), last())
            assertFalse(current.removedTag)
            store.close()
        }
    }

    // ST05、ST08：旧失败不能覆盖新结果，读取失败可重试，关闭后没有有效订阅。
    @Test fun staleQueryAndRetry() = runTest {
        with(SearchFixture(this)) {
            store.updateKeyword("旧")
            runCurrent()
            store.updateKeyword("新")
            runCurrent()
            queries.late.complete(Unit)
            runCurrent()
            assertFalse(current.readFailed)
            assertEquals("新", current.results.single().body)
            queries.fail = true
            store.updateKeyword("失败")
            runCurrent()
            assertTrue(current.readFailed)
            assertFalse(current.isEmpty)
            assertTrue(current.results.isEmpty())
            queries.fail = false
            store.retryRead()
            runCurrent()
            assertEquals("失败", current.results.single().body)
            assertEquals(1, queries.active)
            store.close()
            runCurrent()
            assertEquals(0, queries.active)
            assertEquals(0, tags.items.subscriptionCount.value)
        }
    }

    // ST06：逆序或未填全时保留旧条件，跨午夜与时区变化重新计算有效区间。
    @Test fun dates() = runTest {
        with(SearchFixture(this)) {
            for ((period, days) in listOf(SearchPeriod.Today to 1, SearchPeriod.LastWeek to 7, SearchPeriod.LastMonth to 30)) {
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

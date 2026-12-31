package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.Tag
import com.lazynotes.shared.platform.ohosCalendar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 验证鸿蒙回调、导出模型及列表引用复用，不打开数据库。 */
class OhosTimelineTest {
    @Test
    fun firstStateAndResubscriptionDeliverAllRowsInOrder() = withTimeline {
        store.requestEdit("a", hasDraft = false)
        val first = observe()
        val rows = states.single().rows
        assertEquals(listOf("a", "b"), rows.map { it.id })
        assertEquals(listOf("户外", "灵感"), rows.first().tags.map { it.name })
        assertEquals(rows.first().id, states.single().editingId)
        store.submit("修改")
        assertTrue(states.last().writing)
        assertTrue(states.last().sharesRowsWith(states.first()))

        first.cancel()
        gate.complete(Unit)
        assertEquals(2, states.size)
        assertEquals(listOf("原文", ""), drafts)
        observe()
        assertEquals(rows.map { it.id }, states.last().rows.map { it.id })
        assertEquals(3, states.size)
        assertEquals(listOf("原文", ""), drafts)
    }

    @Test
    fun concurrentSubscriptionsReceiveTheSameSnapshotAndCancelIndependently() = withTimeline {
        val first = observe()
        store.requestEdit("a", hasDraft = false)
        assertTrue(states.last().sharesRowsWith(states.first()))
        // 同一个观察者同时订阅两次，第二次仍须拿到独立的完整首帧。
        val second = observe()
        assertEquals(listOf("a", "b"), states.last().rows.map { it.id })
        store.cancelEdit()
        assertEquals(5, states.size)
        assertSame(states[3], states[4])
        assertTrue(
            states.takeLast(2)
                .all { it.sharesRowsWith(states.first()) && it.editingId == null }
        )
        first.cancel()
        store.requestEdit("b", hasDraft = false)
        assertEquals(6, states.size)
        assertEquals("b", states.last().editingId)
        assertTrue(states.last().sharesRowsWith(states.first()))
        second.cancel()
        store.cancelEdit()
        assertEquals(6, states.size)
    }

    @Test
    fun reselectingSameNoteReplacesDraftWithoutAnotherState() = withTimeline {
        observe()
        store.requestEdit("a", hasDraft = false)
        store.requestEdit("a", hasDraft = true)
        assertEquals(listOf("原文", "原文"), drafts)
        assertEquals(2, states.size)
        assertEquals("a", states.last().editingId)
        assertTrue(states.last().sharesRowsWith(states.first()))
        store.submit("修改")
        assertTrue(states.last().writing)
        assertEquals(2, drafts.size)
    }

    @Test
    fun hiddenSaveClearsDraftImmediatelyAndNeverReplaysIt() = withTimeline {
        store.requestEdit("a", hasDraft = false)
        store.submit("修改")
        val first = observe()
        assertTrue(states.single().writing)
        first.cancel()
        gate.complete(Unit)
        assertEquals(listOf("原文", ""), drafts)
        assertEquals(1, states.size)

        repeat(2) {
            val resumed = observe()
            assertNull(states.last().editingId)
            assertEquals(listOf("a", "b"), states.last().rows.map { it.id })
            resumed.cancel()
        }
        assertEquals(listOf("原文", ""), drafts)
        assertEquals(3, states.size)
    }

    @Test
    fun closingDuringSaveStopsStateAndDraftCallbacks() = withTimeline {
        val subscription = observe()
        store.requestEdit("a", hasDraft = false)
        store.submit("修改")
        assertTrue(states.last().writing)
        subscription.cancel()
        store.close()
        gate.complete(Unit)
        store.cancelEdit()
        assertEquals(listOf("原文"), drafts)
        assertEquals(3, states.size)
    }

    // 仅状态变化可共享数组。仓储推送重排、内容更新和清空时，观察者必须收到完整的新列表。
    @Test
    fun observedRowsFollowRepositoryUpdates() = withTimeline {
        observe()
        val initial = states.single()
        assertTrue(initial.sharesRowsWith(initial.copy(loading = true)))
        assertFalse(initial.sharesRowsWith(initial.copy(rows = initial.rows.toList())))

        val edited = Note("a", "已修改", 600_000, tags = listOf(Tag("3", "工作")))
        check(repo.changes.tryEmit(listOf(Note("b", "第二条", 1), edited)))
        val latest = states.last()
        assertFalse(latest.sharesRowsWith(initial))
        assertEquals(listOf("b", "a"), latest.rows.map { it.id })
        val row = latest.rows.last()
        assertEquals("已修改", row.body)
        assertEquals(listOf("工作"), row.tags.map { it.name })
        assertFalse(row.timeLabel.isNullOrBlank())

        check(repo.changes.tryEmit(emptyList()))
        val empty = states.last()
        assertFalse(empty.sharesRowsWith(latest))
        assertTrue(empty.rows.isEmpty())
    }

    @Test
    fun closedStoreDoesNotReplayStateToNewObservers() = withTimeline {
        val first = observe()
        assertTrue(states.isNotEmpty())
        store.close()
        states.clear()
        observe().cancel()
        first.cancel()
        assertTrue(states.isEmpty())
    }

    private fun withTimeline(test: TimelineFixture.() -> Unit) {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            TimelineFixture(scope).test()
        } finally {
            scope.cancel()
        }
    }

    // 同步收集真实 Store，用 gate 控制保存完成时页面是否仍在观察。
    private class TimelineFixture(scope: CoroutineScope) {
        val gate = CompletableDeferred<Unit>()
        val drafts = mutableListOf<String>()
        val states = mutableListOf<TimelineState>()
        val repo = FakeNotes().also {
            it.gate = gate
            val tags = listOf(Tag("1", "户外"), Tag("2", "灵感"))
            check(
                it.changes.tryEmit(
                    listOf(
                        Note("a", "原文", 0, tags = tags),
                        Note("b", "第二条", 1)
                    )
                )
            )
        }
        val store = TimelineStore(scope, { repo }, ::ohosCalendar, { drafts += it })

        fun observe() = observeTimeline(store) { state ->
            assertSame(store.state.value, state)
            states += state
        }
    }
}

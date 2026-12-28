package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.Tag
import com.lazynotes.shared.platform.observe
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
    // 文案与输入边界由 ComposerFeedbackTest 验证，这里只检查导出字段及空串约定。
    @Test
    fun inputFeedbackExportsSharedFields() {
        fun checkExport(text: String, editing: Boolean) {
            val expected = composerFeedback(text, editing)
            val actual = timelineInputFeedback(text, editing)
            val case = "输入长度 ${text.length}，编辑模式 $editing"
            assertEquals(expected.canSubmit, actual.canSubmit, case)
            assertEquals(expected.showSubmit, actual.showSubmit, case)
            assertEquals(expected.counter.orEmpty(), actual.counter, case)
            assertEquals(expected.warning, actual.warning, case)
            assertEquals(expected.tagsOnly, actual.tagsOnly, case)
        }

        checkExport("  ", false)
        checkExport("", true)
        checkExport("#阅读", false)
        checkExport("#阅读", true)
        checkExport("正文 #Work #work #阅读", false)
        checkExport("字".repeat(1001) + (1..10).joinToString("") { " #标签$it" }, false)
    }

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
        assertTrue(states.takeLast(2).all { it.sharesRowsWith(states.first()) && it.editingId == null })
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

    @Test
    fun newListWithIdenticalElementsStillReturnsEveryRow() {
        val state = TimelinePreviewFixtures.populated()
        val copy = state.copy(rows = state.rows.toList())
        assertFalse(copy.sharesRowsWith(state))
        val rows = copy.rows
        assertEquals(state.rows.map { it.body }, rows.map { it.body })
    }

    @Test
    fun appendAndSaveReturnTheEntireList() {
        val initial = TimelinePreviewFixtures.populated()
        val pending = NoteRow("new", "新增", 0, null, SaveStatus.Pending)
        val appended = initial.copy(rows = initial.rows + pending)
        assertFalse(appended.sharesRowsWith(initial))
        val rows = appended.rows
        assertEquals(initial.rows.map { it.id } + pending.id, rows.map { it.id })
        assertEquals(SaveStatus.Pending, rows.last().saveStatus)
        val saved = initial.copy(rows = initial.rows + NoteRow("new", "新增", 0, null))
        assertFalse(saved.sharesRowsWith(appended))
        val result = saved.rows
        assertEquals(rows.map { it.id }, result.map { it.id })
        assertEquals(SaveStatus.Saved, result.last().saveStatus)
        assertNull(result.last().timeLabel)
    }

    @Test
    fun reorderedAndEditedRowsFollowLatestSnapshotIncludingEmptyList() {
        val initial = TimelinePreviewFixtures.populated()
        val first = initial.rows.first()
        // 两次推送间删除中间行、调整顺序并更新正文、标签和时间头。
        val latest = initial.copy(rows = listOf(
            initial.rows.last(),
            NoteRow(first.id, "已修改", 0, "09:12", tags = listOf(NoteTag(null, "工作"))),
        ))
        assertFalse(latest.sharesRowsWith(initial))
        val rows = latest.rows
        assertEquals(listOf(initial.rows.last().id, first.id), rows.map { it.id })
        assertEquals("已修改", rows.last().body)
        assertEquals("09:12", rows.last().timeLabel)
        assertEquals(listOf("工作"), rows.last().tags.map { it.name })
        val empty = TimelinePreviewFixtures.empty()
        assertFalse(empty.sharesRowsWith(latest))
        assertTrue(empty.rows.isEmpty())
        assertTrue(empty.sharesRowsWith(empty.copy(loading = true)))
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
    private class TimelineFixture(private val scope: CoroutineScope) {
        val gate = CompletableDeferred<Unit>()
        val drafts = mutableListOf<String>()
        val states = mutableListOf<TimelineState>()
        private val replaceDraft = TimelineDraftCallback { drafts += it }
        private val repo = FakeNotes().also {
            it.gate = gate
            val tags = listOf(Tag("1", "户外"), Tag("2", "灵感"))
            check(it.changes.tryEmit(listOf(Note("a", "原文", 0, tags = tags), Note("b", "第二条", 1))))
        }
        val store = TimelineStore(scope, { repo }, ::ohosCalendar, replaceDraft::onReplaceDraft)
        private val observer = TimelineObserver { state ->
            assertSame(store.state.value, state)
            states += state
        }

        fun observe() = store.state.observe(scope, observer::onStateChanged)
    }
}

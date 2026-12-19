@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlin.test.*

private const val DAY = 86_400_000L
private val a = Note("A", "周六", 0)
private val b = Note("B", "第二条", 60_000)

// 查询通知和写入结果分别控制，测试不依赖真实数据库的调度顺序。
internal class FakeNotes : NoteRepository {
    val changes = MutableSharedFlow<List<Note>?>(replay = 1)
    val inserts = mutableListOf<Note>()
    val edits = mutableListOf<Note>()
    val deletes = mutableListOf<String>()
    var active = 0
    var gate: CompletableDeferred<Unit>? = null
    var fails = false
    var found = true

    override fun observeTimeline() = flow {
        active++
        try {
            changes.collect { emit(checkNotNull(it)) }
        } finally {
            active--
        }
    }

    private suspend fun finish(): Boolean {
        gate?.await()
        check(!fails)
        return found
    }

    override suspend fun insert(note: Note) {
        inserts.add(note)
        finish()
    }

    override suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean {
        edits.add(Note(id, body, 0, updatedAtMs))
        return finish()
    }

    override suspend fun delete(id: String): Boolean {
        deletes.add(id)
        return finish()
    }
}

// 固定日期从 2026-01-01 起算，跨年用前一天验证。
private fun calendar(now: Long, offset: Long = 0): TimelineCalendar {
    val start = (now + offset).floorDiv(DAY) * DAY - offset
    return TimelineCalendar(start, start + DAY) { ms ->
        val day = (ms + offset).floorDiv(DAY).toInt()
        val minutes = (ms + offset).mod(DAY).toInt() / 60000
        if (day < 0) LocalStamp(2025, 12, 32 + day, minutes / 60, minutes % 60)
        else LocalStamp(2026, 1, 1 + day, minutes / 60, minutes % 60)
    }
}

private class Fixture(val scope: TestScope) {
    val repo = FakeNotes()
    var time = 600_000L
    var offset = 0L
    private var next = 0
    fun create() = TimelineStore(scope.backgroundScope, { repo }, { calendar(it, offset) },
        { time }, { "id${++next}" })
    val store = create()
    val state get() = store.snapshot
    fun flush() = scope.runCurrent()
    fun show(vararg notes: Note) {
        check(repo.changes.tryEmit(notes.toList()))
        flush()
    }
    fun failRead() {
        check(repo.changes.tryEmit(null))
        flush()
    }
    fun send(text: String) {
        store.changeInput(text)
        store.submit()
        flush()
    }
    fun delete(id: String) {
        store.requestDelete(id)
        store.confirm()
        flush()
    }
}

class TimelineStoreTest {
    @Test fun ts01ReadAndRetry() = runTest {
        with(Fixture(this)) {
            flush()
            assertTrue(state.loading)
            assertFalse(state.isEmpty)
            failRead()
            assertEquals(TimelineError.ReadFailed, state.error)
            assertFalse(state.isEmpty)
            show()
            store.retryRead()
            store.retryRead()
            flush()
            assertTrue(state.isEmpty)
            assertEquals(1, repo.active)
            assertNull(state.error)
        }
    }

    @Test fun ts01bRefreshDoesNotResend() = runTest {
        with(Fixture(this)) {
            show(a, b)
            send("C")
            val c = repo.inserts.single()
            failRead()
            send("D")
            assertEquals(listOf("A", "B"), state.rows.map { it.id })
            assertFalse(state.canSubmit)
            show(a, b, c)
            store.retryRead()
            flush()
            assertEquals(3, state.rowCount)
            assertEquals("D", state.input)
            assertEquals(c.id, state.scrollTargetId)
            assertEquals(1, repo.inserts.size)
            assertTrue(state.canSubmit)
        }
    }

    @Test fun ts01bReadFailsDuringWrite() = runTest {
        with(Fixture(this)) {
            show(a)
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            repo.fails = true
            send("待保存")
            failRead()
            gate.complete(Unit)
            flush()
            assertEquals(TimelineError.ReadFailed, state.error)
            assertFalse(state.writing)
            show(a)
            store.retryRead()
            flush()
            assertEquals(TimelineError.WriteFailed, state.error)
            assertEquals("待保存", state.input)
            assertEquals(1, repo.inserts.size)
        }
    }

    @Test fun ts02Text() = runTest {
        with(Fixture(this)) {
            show(a)
            val rows = state.rows
            for (value in listOf("", " ", "\n\t")) send(value)
            assertTrue(repo.inserts.isEmpty())
            val text = "  一\n\t#词  "
            send(text)
            assertEquals(text, repo.inserts.single().body)
            assertSame(rows, state.rows)
            store.requestEdit(a.id)
            send(" \n")
            assertTrue(repo.edits.isEmpty())
            send(text)
            assertEquals(text, repo.edits.single().body)
        }
    }

    @Test fun ts03DoubleSubmit() = runTest {
        with(Fixture(this)) {
            show()
            store.changeInput("相同")
            store.submit()
            assertTrue(state.writing)
            store.submit()
            store.changeInput("忽略")
            flush()
            assertEquals(1, repo.inserts.size)
            send("相同")
            assertEquals(2, repo.inserts.map { it.id }.distinct().size)
        }
    }

    @Test fun ts04BothOrders() = runTest {
        for (queryFirst in listOf(true, false)) {
            with(Fixture(this)) {
                show()
                val gate = CompletableDeferred<Unit>()
                repo.gate = gate
                send("新笔记")
                val c = repo.inserts.single()
                if (queryFirst) {
                    show(c)
                    assertEquals("新笔记", state.input)
                    assertNull(state.scrollTargetId)
                }
                gate.complete(Unit)
                flush()
                assertEquals("", state.input)
                if (!queryFirst) {
                    assertTrue(state.rows.isEmpty())
                    store.acknowledgeScroll(c.id)
                    show(c)
                }
                assertEquals(c.id, state.rows.single().id)
                assertEquals(c.id, state.scrollTargetId)
                store.acknowledgeScroll(c.id)
                show(c)
                assertNull(state.scrollTargetId)
            }
        }
    }

    @Test fun ts05WriteFailures() = runTest {
        with(Fixture(this)) {
            show(a, b)
            repo.fails = true
            send("保留")
            assertEquals(TimelineError.WriteFailed, state.error)
            assertEquals("保留", state.input)
            assertFalse(state.writing)
            assertEquals(1, repo.inserts.size)
            repo.fails = false
            store.submit()
            flush()
            assertNull(state.error)
            store.requestEdit("A")
            repo.fails = true
            send("修改")
            assertEquals("A", state.editingId)
            assertEquals("修改", state.input)
            assertEquals(1, repo.edits.size)
            repo.fails = false
            store.submit()
            flush()
            assertNull(state.editingId)
            repo.fails = true
            delete("B")
            assertEquals(TimelineError.WriteFailed, state.error)
            store.confirm()
            flush()
            assertEquals(1, repo.deletes.size)
            repo.fails = false
            delete("B")
            assertNull(state.error)
            assertEquals(2, repo.deletes.size)
        }
    }

    @Test fun ts06Discard() = runTest {
        with(Fixture(this)) {
            show(a)
            store.changeInput("X")
            store.requestEdit("A")
            assertEquals(ConfirmationKind.DiscardInput, state.confirmation?.kind)
            store.dismiss()
            assertEquals("X", state.input)
            store.requestEdit("A")
            store.confirm()
            assertEquals(a.body, state.input)
            store.cancelEdit()
            assertEquals("", state.input)
        }
    }

    @Test fun ts07Reselect() = runTest {
        with(Fixture(this)) {
            show(a, b)
            store.acknowledgeScroll("B")
            store.requestEdit("A")
            store.changeInput("周日")
            show(a, b)
            assertEquals("周日", state.input)
            store.requestEdit("A")
            assertEquals("周六", state.input)
            assertNull(state.confirmation)
            assertTrue(repo.edits.isEmpty())
            send("更新")
            assertEquals("A", repo.edits.single().id)
            show(a.copy(body = "更新", updatedAtMs = time), b)
            assertEquals(0L, state.rowAt(0).createdAtMs)
            assertEquals("A", state.rowAt(0).id)
            assertNull(state.scrollTargetId)
        }
    }

    @Test fun ts08Delete() = runTest {
        with(Fixture(this)) {
            show(a, b)
            store.requestEdit("A")
            store.changeInput("未保存")
            store.requestDelete("B")
            store.dismiss()
            assertTrue(repo.deletes.isEmpty())
            delete("B")
            show(a)
            assertEquals("未保存", state.input)
            delete("A")
            show()
            assertTrue(state.isEmpty)
            assertNull(state.editingId)
            assertEquals("", state.input)
        }
    }

    @Test fun ts09MissingAndOwnDelete() = runTest {
        with(Fixture(this)) {
            show(a, b)
            store.requestEdit("A")
            store.changeInput("保留")
            show(b)
            assertEquals("保留", state.input)
            assertFalse(state.canSubmit)
            assertEquals(TimelineError.MissingNote, state.error)
            store.cancelEdit()
            store.changeInput("X")
            store.requestEdit("B")
            show()
            store.confirm()
            assertEquals("X", state.input)
            show(a, b)
            store.requestEdit("A")
            store.confirm()
            repo.found = false
            send("修改")
            assertTrue(state.editingTargetMissing)
            assertTrue(repo.inserts.isEmpty())
            store.cancelEdit()
            delete("B")
            assertEquals(TimelineError.MissingNote, state.error)
            repo.found = true
            store.requestEdit("A")
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            delete("A")
            show(b)
            assertNull(state.error)
            gate.complete(Unit)
            flush()
            assertNull(state.editingId)
            assertNull(state.error)
        }
    }

    @Test fun ts10Boundary() {
        val notes = listOf(-60_000L, 60_000L, 360_000L, 660_001L)
            .map { Note("$it", "内容", it) }
        assertEquals(listOf("昨天 23:59", "00:01", null, "00:11"),
            calendar(0).rows(notes).map { it.timeLabel })
    }

    @Test fun ts11TimeChange() = runTest {
        with(Fixture(this)) {
            val notes = listOf(600, 604, 608).map { Note("$it", "内容", it * 60000L) }
            show(*notes.toTypedArray())
            assertNull(state.rowAt(2).timeLabel)
            show(notes.first(), notes.last())
            assertEquals("10:08", state.rowAt(1).timeLabel)
            time = DAY
            store.refreshTime()
            assertEquals("昨天 10:08", state.rowAt(1).timeLabel)
            offset = 3600000L
            store.refreshTime()
            assertEquals("昨天 11:08", state.rowAt(1).timeLabel)
            assertEquals("2025年12月31日 23:59", calendar(DAY).rows(listOf(Note("x","x",-60000))).single().timeLabel)
        }
    }

    @Test fun ts11MidnightWithoutNewRows() = runTest {
        with(Fixture(this)) {
            show(a)
            assertEquals("00:00", state.rowAt(0).timeLabel)
            val remaining = DAY - time
            time = DAY
            testScheduler.advanceTimeBy(remaining)
            flush()
            assertEquals("昨天 00:00", state.rowAt(0).timeLabel)
        }
    }

    @Test fun ts12Scroll() = runTest {
        with(Fixture(this)) {
            show(a)
            assertEquals("A", state.scrollTargetId)
            send("B")
            val added = repo.inserts.single()
            show(a, added)
            store.acknowledgeScroll("A")
            assertEquals(added.id, state.scrollTargetId)
            store.acknowledgeScroll(added.id)
            val sub = store.watch { assertNull(it.scrollTargetId) }
            sub.cancel()
            assertNull(state.scrollTargetId)
        }
    }

    @Test fun ts13Subscription() = runTest {
        with(Fixture(this)) {
            show(a)
            val seen = mutableListOf<String>()
            val one = store.watch { seen += it.input }
            assertEquals(listOf(""), seen)
            one.cancel()
            one.cancel()
            store.changeInput("新值")
            flush()
            assertEquals(1, seen.size)
            val two = store.watch { seen += it.input }
            assertEquals("新值", seen.last())
            store.close()
            store.changeInput("已关闭")
            flush()
            assertEquals(2, seen.size)
            assertEquals(0, repo.active)
            two.cancel()
        }
    }

    @Test fun ts13CloseDuringWrite() = runTest {
        with(Fixture(this)) {
            show(a)
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            send("写入中")
            val seen = mutableListOf<TimelineState>()
            store.watch { seen += it }
            store.close()
            gate.complete(Unit)
            flush()
            assertNull(seen.single().error)
            assertEquals(0, repo.active)
        }
    }

    @Test fun ts14Recreate() = runTest {
        for (editing in listOf(true, false)) {
            with(Fixture(this)) {
                show(a, b)
                if (editing) store.requestEdit("A")
                store.changeInput("未保存")
                store.requestDelete("B")
                store.close()
                val fresh = create()
                flush()
                assertEquals(2, fresh.snapshot.rowCount)
                assertEquals("", fresh.snapshot.input)
                assertNull(fresh.snapshot.confirmation)
                assertNull(fresh.snapshot.editingId)
                fresh.close()
            }
        }
    }
}

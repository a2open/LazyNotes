@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteRepository
import com.lazynotes.shared.notes.Tag
import com.lazynotes.shared.notes.TagChoice
import com.lazynotes.shared.notes.TagResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlin.test.*

private const val DAY = 86_400_000L
private val a = Note("A", "周六", 0)
private val b = Note("B", "第二条", 60_000)

// 查询通知和写入结果分别控制，测试不依赖真实数据库的调度顺序。
internal class FakeNotes : NoteRepository {
    val failedNotes = kotlinx.coroutines.flow.MutableStateFlow(emptySet<String>())
    override fun observeFailedNotes() = failedNotes
    val changes = MutableSharedFlow<List<Note>?>(replay = 1)
    val inserts = mutableListOf<Note>()
    val insertTags = mutableListOf<List<String>>()
    val edits = mutableListOf<Note>()
    val deletes = mutableListOf<String>()
    var active = 0
    var gate: CompletableDeferred<Unit>? = null
    var fails = false
    var found = true
    var noteTagsById: Map<String, List<com.lazynotes.shared.notes.Tag>?> = emptyMap()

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

    override suspend fun insert(note: Note, tagNames: List<String>) {
        insertTags.add(tagNames)
        inserts.add(note)
        finish()
    }

    override suspend fun noteTags(id: String): List<com.lazynotes.shared.notes.Tag>? = noteTagsById[id]

    override suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult =
        error("当前时间线不应修改标签")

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

private class Fixture(val scope: TestScope, val repo: FakeNotes = FakeNotes()) {
    var time = 600_000L
    var offset = 0L
    private var next = 0
    // 模拟页面持有的原生草稿，记录 Store 主动发出的替换，包含相同正文的重载。
    var draft = ""
    val replacements = mutableListOf<String>()
    val store = TimelineStore(scope.backgroundScope, { repo }, { calendar(it, offset) },
        { draft = it; replacements += it }, { time }, { "id${++next}" })
    fun edit(id: String) = store.requestEdit(id, hasDraft = draft.isNotEmpty())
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
        draft = text
        store.submit(draft)
        flush()
    }
    fun delete(id: String) {
        store.requestDelete(id)
        flush()
    }
}

class TimelineStoreTest {
    // 云端失败不改变本地保存语义，未受影响的行保持身份，恢复后清除标记。
    @Test fun cloudFailureKeepsLocalNoteEditable() = runTest {
        val fixture = Fixture(this)
        fixture.show(a, b)
        val second = fixture.state.rows.last()
        fixture.repo.failedNotes.value = setOf(a.id)
        fixture.flush()
        assertTrue(fixture.state.rows.first().syncFailed)
        assertEquals(SaveStatus.Saved, fixture.state.rows.first().saveStatus)
        assertSame(second, fixture.state.rows.last())
        fixture.store.retrySave(a.id)
        fixture.edit(a.id)
        assertEquals(a.body, fixture.draft)
        fixture.repo.failedNotes.value = emptySet()
        fixture.flush()
        assertFalse(fixture.state.rows.first().syncFailed)
        assertTrue(fixture.repo.inserts.isEmpty())
        fixture.store.close()
    }

    // L01：超限不触发草稿替换或乐观写入，旧长文仍可读、修正或删除。
    @Test fun rejectExcessBeforeWriting() = runTest {
        with(Fixture(this)) {
            val long = "字".repeat(1001)
            show(a.copy(body = long), b.copy(body = long))
            for (input in listOf(long, "正文 " + (1..10).joinToString(" ") { "#t$it" })) {
                send(input)
                assertEquals(input, draft)
                assertEquals(2, state.rows.size)
                assertTrue(repo.inserts.isEmpty())
                assertTrue(replacements.isEmpty())
            }
            send(long.dropLast(1))
            assertEquals(1, repo.inserts.size)
            edit(a.id)
            assertEquals(long, draft)
            send(long)
            assertEquals(long, draft)
            assertTrue(repo.edits.isEmpty())
            send(long.dropLast(1))
            assertEquals(1, repo.edits.size)
            delete(b.id)
            assertEquals(listOf(b.id), repo.deletes)
        }
    }

    // 大列表发送立即追加新气泡，仅清空一次。
    @Test fun submitAppendsAndClearsOnce() = runTest {
        with(Fixture(this)) {
            show(*Array(10_000) { Note("id-$it", "正文", it.toLong()) })
            val initial = state
            send("A")
            assertEquals(10_001, state.rows.size)
            assertSame(initial.rows.first(), state.rows.first())
            assertEquals("A", repo.inserts.single().body)
            assertEquals(listOf(""), replacements)
            store.refreshTime()
            assertFalse(state.sharesRowsWith(initial))
        }
    }

    // 只有主动重选和取消编辑重置控件，查询刷新、写入失败和删除其他行保留光标。
    @Test fun editorResetTracksExplicitReplacements() = runTest {
        with(Fixture(this)) {
            show(a, b)
            edit(a.id)
            draft = "正在修改"
            show(a, b)
            repo.fails = true
            store.submit(draft)
            flush()
            assertEquals(listOf(a.body), replacements)
            repo.fails = false
            delete(b.id)
            assertEquals(listOf(a.body), replacements)
            edit(a.id)
            assertEquals(listOf(a.body, a.body), replacements)
            assertEquals(a.body, draft)
            store.cancelEdit()
            assertEquals(listOf(a.body, a.body, ""), replacements)
        }
    }

    // ts01：初始加载、读取失败与重试恢复；恢复后应保持单一活跃订阅。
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

    // ts01b：读取失败与重试期间保留草稿与滚动目标，且不会重复提交已写入笔记。
    @Test fun ts01bRefreshDoesNotResend() = runTest {
        with(Fixture(this)) {
            show(a, b)
            send("C")
            val c = repo.inserts.single()
            failRead()
            send("D")
            assertEquals(listOf("A", "B", c.id), state.rows.map { it.id })
            assertFalse(state.canWrite)
            show(a, b, c)
            store.retryRead()
            flush()
            assertEquals(3, state.rows.size)
            assertEquals("D", draft)
            assertEquals(c.id, state.scrollRequest?.id)
            assertEquals(1, repo.inserts.size)
            assertTrue(state.canWrite)
        }
    }

    // ts01b：写入未完成时发生读取失败，重试读取恢复后仍需暴露该次写入失败。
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
            val failed = state.rows.last()
            assertTrue(failed.canShowMenu)
            assertEquals("待保存", failed.body)
            assertEquals(SaveStatus.Failed, failed.saveStatus)
            assertFalse(state.canWrite)
            store.retrySave(failed.id)
            store.requestDelete(failed.id)
            flush()
            assertNull(state.confirmation)
            assertEquals(1, repo.inserts.size)
            show(a)
            store.retryRead()
            flush()
            assertNull(state.error)
            assertEquals(SaveStatus.Failed, state.rows.last().saveStatus)
            assertEquals("待保存", state.rows.last().body)
            assertEquals("", draft)
            assertEquals(1, repo.inserts.size)
        }
    }

    // ST01：临时行显示名称，失败重试复用同一份解析结果，查询到达后才使用标签 ID。
    @Test fun st01TaggedRetry() = runTest {
        with(Fixture(this)) {
            show()
            send("#工作 #灵感")
            assertEquals("#工作 #灵感", draft)
            assertTrue(repo.inserts.isEmpty())
            repo.fails = true
            send("记录 #Work #work")
            val note = repo.inserts.single()
            assertEquals("记录", note.body)
            val failed = state.rows.single()
            assertEquals(SaveStatus.Failed, failed.saveStatus)
            assertEquals("Work", failed.tags.single().name)
            assertNull(failed.tags.single().id)
            draft = "下一条"
            repo.fails = false
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            store.retrySave(note.id)
            flush()
            assertEquals(listOf(note, note), repo.inserts)
            assertEquals(listOf(listOf("Work"), listOf("Work")), repo.insertTags)
            val saved = note.copy(tags = listOf(Tag("w", "Work")))
            show(saved)
            gate.complete(Unit)
            flush()
            assertEquals("下一条", draft)
            assertEquals("w", state.rows.single().tags.single().id)
            val before = state
            show(saved.copy())
            assertTrue(state.sharesRowsWith(before))
            show(saved.copy(tags = listOf(Tag("w", "项目"))))
            assertEquals("项目", state.rows.single().tags.single().name)
            assertFalse(state.sharesRowsWith(before))
            store.requestEdit(note.id, false)
            send("原文 #Work")
            assertEquals("原文 #Work", repo.edits.single().body)
        }
    }

    // ST01：写入先完成时，标签名称可展示，但要等查询补齐 ID 才能编辑。
    @Test fun tagEditingWaitsForIds() = runTest {
        with(Fixture(this)) {
            show()
            send("记录 #Work")
            assertEquals(SaveStatus.Saved, state.rows.single().saveStatus)
            assertFalse(state.rows.single().canEditTags)
            show(repo.inserts.single().copy(tags = listOf(Tag("w", "Work"))))
            assertTrue(state.rows.single().canEditTags)
        }
    }

    // ST07：本地删除与查询通知不论谁先到，搜索定位都应结束并提示目标缺失。
    @Test fun deletingSearchTargetKeepsMissingError() = runTest {
        for (queryFirst in listOf(true, false)) {
            with(Fixture(this)) {
                show(a, b)
                store.locateNote(a.id)
                val gate = CompletableDeferred<Unit>()
                repo.gate = gate
                delete(a.id)
                if (queryFirst) show(b)
                gate.complete(Unit)
                flush()
                if (!queryFirst) show(b)
                assertNull(state.scrollRequest)
                assertEquals(TimelineError.MissingNote, state.error)
                store.close()
            }
        }
    }

    // ST07：冷启动时用户定位优先，定位后触发短暂高亮，目标缺失时提示不存在。
    @Test fun st07ScrollSequence() = runTest {
        with(Fixture(this)) {
            store.locateNote(a.id)
            failRead()
            store.retryRead()
            show(a, b)
            assertEquals(a.id, state.scrollRequest?.id)
            store.acknowledgeScroll(a.id)
            assertEquals(a.id, state.highlightedId)
            advanceTimeBy(1501)
            assertNull(state.highlightedId)
            store.locateNote(b.id)
            show(a)
            assertNull(state.scrollRequest)
            assertEquals(TimelineError.MissingNote, state.error)
        }
    }

    // ts02：拒绝全空白输入，保留有效输入的首尾空白与换行，且不破坏未变列表引用。
    @Test fun ts02Text() = runTest {
        with(Fixture(this)) {
            show(a)
            val rows = state.rows
            for (value in listOf("", " ", "\n\t")) send(value)
            assertTrue(repo.inserts.isEmpty())
            assertSame(rows, state.rows)
            val text = "  一\n\tC#  "
            send(text)
            assertEquals(text, repo.inserts.single().body)
            assertEquals(text, state.rows.last().body)
            edit(a.id)
            send(" \n")
            assertTrue(repo.edits.isEmpty())
            send(text)
            assertEquals(text, repo.edits.single().body)
        }
    }

    // ts03：同步清空阻止误触连发，再输入相同内容时允许独立提交。
    @Test fun ts03DoubleSubmit() = runTest {
        with(Fixture(this)) {
            show()
            draft = "相同"
            store.submit(draft)
            assertTrue(state.canWrite)
            assertEquals("", draft)
            store.submit(draft)
            assertEquals(listOf(""), replacements)
            flush()
            assertEquals(1, repo.inserts.size)
            send("相同")
            assertEquals(2, repo.inserts.map { it.id }.distinct().size)
        }
    }

    // ts04：覆盖“查询先到达”与“写入先完成”两种时序，临时气泡可立即定位，入库不重复定位。
    @Test fun ts04BothOrders() = runTest {
        for (queryFirst in listOf(true, false)) {
            with(Fixture(this)) {
                show()
                val gate = CompletableDeferred<Unit>()
                repo.gate = gate
                send("新笔记")
                val c = repo.inserts.single()
                assertEquals("", draft)
                assertEquals(c.id, state.scrollRequest?.id)
                store.acknowledgeScroll(state.scrollRequest!!.id)
                draft = "下一条"
                if (queryFirst) show(c)
                gate.complete(Unit)
                flush()
                assertEquals(SaveStatus.Saved, state.rows.single().saveStatus)
                if (!queryFirst) show(c)
                assertEquals("下一条", draft)
                assertEquals(c.id, state.rows.single().id)
                assertNull(state.scrollRequest?.id)
            }
        }
    }

    // ts05：新建失败由气泡重试，编辑、删除失败时保留草稿/编辑态/错误状态，确认弹窗不重复触发。
    @Test fun ts05WriteFailures() = runTest {
        with(Fixture(this)) {
            show(a, b)
            repo.fails = true
            send("保留")
            assertNull(state.error)
            assertEquals("", draft)
            assertEquals(SaveStatus.Failed, state.rows.last().saveStatus)
            val failed = repo.inserts.single()
            repo.fails = false
            store.retrySave(failed.id)
            flush()
            assertNull(state.error)
            edit("A")
            repo.fails = true
            send("修改")
            assertEquals("A", state.editingId)
            assertEquals("修改", draft)
            assertEquals(1, repo.edits.size)
            repo.fails = false
            store.submit(draft)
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

    // 第一条阻塞时继续发送；查询、跨日刷新和手动重试都不能覆盖新输入。
    @Test fun independentInsertsAndRetry() = runTest {
        with(Fixture(this)) {
            show()
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            send("第一条")
            val first = repo.inserts.single()
            scope.advanceTimeBy(299)
            flush()
            assertEquals(SaveStatus.Pending, state.rows.single().saveStatus)
            assertFalse(state.rows.single().canShowMenu)
            scope.advanceTimeBy(1)
            flush()
            assertEquals(SaveStatus.Saving, state.rows.single().saveStatus)
            assertFalse(state.rows.single().canShowMenu)
            repo.gate = null
            time += 1000
            send("第二条")
            val second = repo.inserts.last()
            show(second)
            draft = "第三条"
            repo.fails = true
            gate.complete(Unit)
            flush()
            time += DAY
            store.refreshTime()
            assertEquals(listOf(first.id, second.id), state.rows.map { it.id })
            assertEquals(SaveStatus.Failed, state.rows.first().saveStatus)
            assertEquals(second.id, state.scrollRequest?.id)
            assertEquals(2, repo.inserts.size)
            repo.fails = false
            repeat(2) { store.retrySave(first.id) }
            flush()
            show(first, second)
            assertEquals(listOf(first, second, first), repo.inserts)
            assertEquals(2, state.rows.size)
            assertTrue(state.rows.all { it.saveStatus == SaveStatus.Saved })
            assertEquals("第三条", draft)
            assertEquals(second.id, state.scrollRequest?.id)
        }
    }

    // 新增成功但查询尚未包含它，删除后的空查询又先于删除回调到达。
    @Test fun deleteBeforeFirstInsertEmission() = runTest {
        with(Fixture(this)) {
            show()
            send("临时笔记")
            val id = repo.inserts.single().id
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            delete(id)
            show()
            gate.complete(Unit)
            flush()
            assertEquals(listOf(id), repo.deletes)
            assertNull(state.error)
            assertTrue(state.isEmpty)
            assertNull(state.scrollRequest?.id)
        }
    }

    // 失败项直接移除，不能删除数据库记录或清空编辑草稿。
    @Test fun discardFailedInsert() = runTest {
        with(Fixture(this)) {
            show(a)
            repo.fails = true
            send("未入库")
            val id = repo.inserts.single().id
            edit(a.id)
            draft = "正在修改"
            store.requestDelete(id)
            assertNull(state.confirmation)
            assertEquals(a.id, state.rows.single().id)
            store.retrySave(id)
            flush()
            assertTrue(repo.deletes.isEmpty())
            assertEquals(1, repo.inserts.size)
            assertEquals(a.id, state.rows.single().id)
            assertEquals(a.id, state.editingId)
            assertEquals("正在修改", draft)
            assertNull(state.scrollRequest?.id)
        }
    }

    // ts06：有草稿时切换编辑需经放弃确认；取消弹窗保留草稿，取消编辑清空输入。
    @Test fun ts06Discard() = runTest {
        with(Fixture(this)) {
            show(a)
            draft = "X"
            edit("A")
            assertEquals(a.id, state.confirmation?.id)
            store.dismiss()
            assertEquals("X", draft)
            edit("A")
            store.confirm()
            assertEquals(a.body, draft)
            store.cancelEdit()
            assertEquals("", draft)
        }
    }

    // 纯空白不能提交，但切换编辑仍需征得丢弃确认。
    @Test fun whitespaceDraftNeedsConfirmation() = runTest {
        with(Fixture(this)) {
            show(a)
            send("  \n")
            edit(a.id)
            assertEquals(a.id, state.confirmation?.id)
            store.dismiss()
            assertEquals("  \n", draft)
            assertTrue(replacements.isEmpty())
        }
    }

    // 已关闭页面不再接收同步的重载或清空回调。
    @Test fun closedStoreDoesNotReplaceDraft() = runTest {
        with(Fixture(this)) {
            show(a)
            edit(a.id)
            draft = "未保存"
            store.close()
            edit(a.id)
            store.cancelEdit()
            assertEquals(listOf(a.body), replacements)
            assertEquals("未保存", draft)
        }
    }

    // ts07：重选当前编辑项直接重载原文且不弹确认；编辑后保留原创建时间与滚动位置。
    @Test fun ts07Reselect() = runTest {
        with(Fixture(this)) {
            show(a, b)
            store.acknowledgeScroll(state.scrollRequest!!.id)
            edit("A")
            draft = "周日"
            show(a, b)
            assertEquals("周日", draft)
            edit("A")
            assertEquals("周六", draft)
            assertNull(state.confirmation)
            assertTrue(repo.edits.isEmpty())
            send("更新")
            assertEquals("A", repo.edits.single().id)
            show(a.copy(body = "更新", updatedAtMs = time), b)
            assertEquals(0L, state.rows[0].createdAtMs)
            assertEquals("A", state.rows[0].id)
            assertNull(state.scrollRequest?.id)
        }
    }

    // ts08：删除非当前编辑项时不丢失正在编辑的草稿；删除当前编辑项则清空编辑态。
    @Test fun ts08Delete() = runTest {
        with(Fixture(this)) {
            show(a, b)
            edit("A")
            draft = "未保存"
            store.requestDelete("B")
            assertNull(state.confirmation)
            assertTrue(state.writing)
            // 写入完成前重复点击只允许一次删除。
            store.requestDelete("B")
            flush()
            assertEquals(listOf("B"), repo.deletes)
            show(a)
            assertEquals("未保存", draft)
            delete("A")
            show()
            assertTrue(state.isEmpty)
            assertNull(state.editingId)
            assertEquals("", draft)
        }
    }

    // ts09：编辑目标被删除后在提交时返回 MissingNote 并清空草稿；删除其他目标缺失不清空当前编辑；自身删除不误报缺失。
    @Test fun ts09MissingAndOwnDelete() = runTest {
        with(Fixture(this)) {
            show(a, b)
            edit("A")
            draft = "待提交"
            show(b)
            assertNull(state.error)
            assertTrue(state.canWrite)
            repo.found = false
            store.submit(draft)
            flush()
            assertEquals(TimelineError.MissingNote, state.error)
            assertEquals("", draft)
            assertNull(state.editingId)
            assertTrue(repo.inserts.isEmpty())
            // 放弃草稿弹窗确认时目标已消失，应保留原草稿并报 MissingNote。
            draft = "X"
            edit("B")
            show()
            store.confirm()
            assertEquals("X", draft)
            assertEquals(TimelineError.MissingNote, state.error)
            // 删除其他笔记返回 MissingNote 时，不能清空当前正在编辑的草稿。
            show(a, b)
            edit("A")
            store.confirm()
            draft = "保留"
            delete("B")
            assertEquals(TimelineError.MissingNote, state.error)
            assertEquals("A", state.editingId)
            assertEquals("保留", draft)
            // 主动删除当前编辑项且先到查询已移除 A 时，不误报 MissingNote。
            repo.found = true
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            delete("A")
            show(b)
            assertNull(state.error)
            gate.complete(Unit)
            flush()
            assertNull(state.editingId)
            assertEquals("", draft)
            assertNull(state.error)
        }
    }

    // ts10：验证跨日标签（昨天/今天）与 5 分钟合并显示边界（正好 5 分钟隐藏，超时显示）。
    @Test fun ts10Boundary() {
        val notes = listOf(-60_000L, 60_000L, 360_000L, 660_001L)
            .map { Note("$it", "内容", it) }
        assertEquals(listOf("昨天 23:59", "00:01", null, "00:11"),
            calendar(0).rows(notes).map { it.timeLabel })
    }

    // ts11：中间笔记删除导致间隔超过 5 分钟、跨天、换时区和跨年时需正确重算时间标签。
    @Test fun ts11TimeChange() = runTest {
        with(Fixture(this)) {
            val notes = listOf(600, 604, 608).map { Note("$it", "内容", it * 60000L) }
            show(*notes.toTypedArray())
            assertNull(state.rows[2].timeLabel)
            show(notes.first(), notes.last())
            assertEquals("10:08", state.rows[1].timeLabel)
            time = DAY
            store.refreshTime()
            assertEquals("昨天 10:08", state.rows[1].timeLabel)
            offset = 3600000L
            store.refreshTime()
            assertEquals("昨天 11:08", state.rows[1].timeLabel)
            assertEquals("2025年12月31日 23:59", calendar(DAY).rows(listOf(Note("x","x",-60000))).single().timeLabel)
        }
    }

    // ts11：跨午夜即使没有新笔记或数据推送，定时任务也应自动刷新时间标签。
    @Test fun ts11MidnightWithoutNewRows() = runTest {
        with(Fixture(this)) {
            show(a)
            assertEquals("00:00", state.rows[0].timeLabel)
            val remaining = DAY - time
            time = DAY
            testScheduler.advanceTimeBy(remaining)
            flush()
            assertEquals("昨天 00:00", state.rows[0].timeLabel)
        }
    }

    // 时区变化后只在新的本地午夜刷新，旧定时任务不能再次替换列表。
    @Test fun timeZoneChangeReplacesMidnightTask() = runTest {
        with(Fixture(this)) {
            show(a)
            val hour = 3_600_000L
            offset = hour
            store.refreshTime()
            flush()
            val untilMidnight = DAY - hour - time
            time = DAY - hour
            scope.advanceTimeBy(untilMidnight)
            flush()
            val refreshed = state.rows
            assertEquals("昨天 01:00", refreshed.single().timeLabel)
            time = DAY
            scope.advanceTimeBy(hour)
            flush()
            assertSame(refreshed, state.rows)
            // 下一天仍按新时区刷新，确保首次触发后任务没有结束。
            time = 2 * DAY - hour
            scope.advanceTimeBy(DAY - hour)
            flush()
            assertEquals("1月1日 01:00", state.rows.single().timeLabel)
        }
    }

    // 时间回拨后，新气泡插入历史记录之间，前后两条的时间头都需要重算。
    @Test fun clockRollbackRegroupsPendingRow() = runTest {
        with(Fixture(this)) {
            val later = Note("later", "原来的末条", 480_000L)
            show(a, later)
            assertEquals("00:08", state.rows.last().timeLabel)
            time = 240_000L
            repo.fails = true
            send("回拨后发送")
            val pending = repo.inserts.single()
            assertEquals(listOf(a.id, pending.id, later.id), state.rows.map { it.id })
            assertEquals(listOf("00:00", null, null), state.rows.map { it.timeLabel })
            assertEquals(pending.id, state.scrollRequest?.id)
            delete(pending.id)
            assertEquals("00:08", state.rows.last().timeLabel)
        }
    }

    // ts12：过期滚动目标的确认不应清掉更新后的目标，确认当前目标后不再重复触发。
    @Test fun ts12Scroll() = runTest {
        with(Fixture(this)) {
            show(a)
            assertEquals("A", state.scrollRequest?.id)
            val previous = state.scrollRequest!!.id
            send("B")
            val added = repo.inserts.single()
            show(a, added)
            store.acknowledgeScroll(previous)
            assertEquals(added.id, state.scrollRequest?.id)
            store.acknowledgeScroll(state.scrollRequest!!.id)
            val sub = scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                store.state.collect { assertNull(it.scrollRequest?.id) }
            }
            sub.cancel()
            assertNull(state.scrollRequest?.id)
        }
    }

    // ts13：订阅立即收到当前快照；重复取消安全；close() 后停止发布并回收仓储订阅。
    @Test fun ts13Subscription() = runTest {
        with(Fixture(this)) {
            show(a)
            val seen = mutableListOf<String>()
            val one = scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                store.state.collect { seen += it.confirmation?.id.orEmpty() }
            }
            assertEquals(listOf(""), seen)
            one.cancel()
            one.cancel()
            store.requestEdit(a.id, hasDraft = true)
            flush()
            assertEquals(1, seen.size)
            val two = scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                store.state.collect { seen += it.confirmation?.id.orEmpty() }
            }
            assertEquals(a.id, seen.last())
            store.close()
            store.dismiss()
            flush()
            assertEquals(2, seen.size)
            assertEquals(0, repo.active)
            two.cancel()
        }
    }

    // ts13：写入过程中关闭 Store 时不产生错误状态，并完整取消仓储订阅。
    @Test fun ts13CloseDuringWrite() = runTest {
        with(Fixture(this)) {
            show(a)
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            send("写入中")
            val seen = mutableListOf<TimelineState>()
            val sub = scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                store.state.collect { seen += it }
            }
            store.close()
            gate.complete(Unit)
            flush()
            assertEquals("", draft)
            assertNull(seen.single().error)
            assertEquals(0, repo.active)
            sub.cancel()
        }
    }

    // ts14：重建 Store 后应从仓储重新加载列表，且不保留旧实例的草稿、确认弹窗或编辑态。
    @Test fun ts14Recreate() = runTest {
        for (editing in listOf(true, false)) {
            with(Fixture(this)) {
                show(a, b)
                if (editing) edit("A")
                draft = "未保存"
                edit("B")
                assertEquals("B", state.confirmation?.id)
                store.close()
                val fresh = Fixture(scope, repo)
                flush()
                assertEquals(2, fresh.state.rows.size)
                assertEquals("", fresh.draft)
                assertTrue(fresh.replacements.isEmpty())
                assertNull(fresh.state.confirmation)
                assertNull(fresh.state.editingId)
                fresh.store.close()
            }
        }
    }
}

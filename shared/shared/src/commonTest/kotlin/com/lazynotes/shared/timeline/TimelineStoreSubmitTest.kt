@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.Tag
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** 时间线发送、草稿提交、读取失败重试与临时标签处理测试。 */
class TimelineStoreSubmitTest {
    // 粘贴异常标签时整条草稿留下，修正后只提交一次。编辑时井号仍是字面正文。
    @Test
    fun invalidPasteKeepsDraftAndDoesNotWrite() = runTest {
        with(Fixture(this)) {
            show(a)
            val text = "原文 #正常 #wo\uFEFFrk"
            send(text)
            assertEquals(text, draft)
            assertTrue(repo.inserts.isEmpty())
            assertTrue(replacements.isEmpty())
            assertEquals(listOf(a.id), state.rows.map { it.id })
            send("原文 #正常 #work")
            assertEquals("原文", repo.inserts.single().body)
            edit(a.id)
            send(" \uFEFF\n")
            assertEquals(" \uFEFF\n", draft)
            assertTrue(repo.edits.isEmpty())
            send(text)
            assertEquals(1, repo.edits.size)
        }
    }

    // 云端失败不改变本地保存语义，未受影响的行保持身份，恢复后清除标记。
    @Test
    fun cloudFailureKeepsLocalNoteEditable() = runTest {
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
    @Test
    fun rejectExcessBeforeWriting() = runTest {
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

    // 写入完成后只有新增气泡的状态变化，历史行与时间分组应保留，草稿只清空一次。
    @Test
    fun submitAppendsAndClearsOnce() = runTest {
        with(Fixture(this)) {
            show(*Array(10_000) { Note("id-$it", "正文", it.toLong()) })
            val initial = state
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            time = 10_000
            send("新增")
            val pending = state
            val inserted = repo.inserts.single()
            assertEquals("新增", inserted.body)
            assertEquals(10_001, pending.rows.size)
            assertEquals(inserted.id, pending.rows.last().id)
            assertFalse(pending.sharesRowsWith(initial))
            assertSame(initial.rows.first(), pending.rows.first())
            assertEquals(SaveStatus.Pending, pending.rows.last().saveStatus)
            assertNull(pending.rows.last().timeLabel)

            gate.complete(Unit)
            flush()
            assertFalse(state.sharesRowsWith(pending))
            assertEquals(pending.rows.map { it.id }, state.rows.map { it.id })
            assertSame(initial.rows.first(), state.rows.first())
            assertEquals(SaveStatus.Saved, state.rows.last().saveStatus)
            assertNull(state.rows.last().timeLabel)
            store.refreshTime()
            assertFalse(state.sharesRowsWith(initial))
            assertEquals(listOf(""), replacements)
        }
    }

    // 只有主动重选和取消编辑重置控件，查询刷新、写入失败和删除其他行保留光标。
    @Test
    fun editorResetTracksExplicitReplacements() = runTest {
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
    @Test
    fun ts01ReadAndRetry() = runTest {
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
    @Test
    fun ts01bRefreshDoesNotResend() = runTest {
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
    @Test
    fun ts01bReadFailsDuringWrite() = runTest {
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
    @Test
    fun st01TaggedRetry() = runTest {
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
    @Test
    fun tagEditingWaitsForIds() = runTest {
        with(Fixture(this)) {
            show()
            send("记录 #Work")
            assertEquals(SaveStatus.Saved, state.rows.single().saveStatus)
            assertFalse(state.rows.single().canEditTags)
            show(repo.inserts.single().copy(tags = listOf(Tag("w", "Work"))))
            assertTrue(state.rows.single().canEditTags)
        }
    }

    // ts02：拒绝全空白输入，保留有效输入的首尾空白与换行，且不破坏未变列表引用。
    @Test
    fun ts02Text() = runTest {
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
    @Test
    fun ts03DoubleSubmit() = runTest {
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
    @Test
    fun ts04BothOrders() = runTest {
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
    @Test
    fun ts05WriteFailures() = runTest {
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
    @Test
    fun independentInsertsAndRetry() = runTest {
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
    @Test
    fun deleteBeforeFirstInsertEmission() = runTest {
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
    @Test
    fun discardFailedInsert() = runTest {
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
}

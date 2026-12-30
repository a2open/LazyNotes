@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.timeline

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** 时间线编辑、放弃草稿确认与删除边界测试。 */
class TimelineStoreEditDeleteTest {
    // ST07：本地删除与查询通知不论谁先到，搜索定位都应结束并提示目标缺失。
    @Test
    fun deletingSearchTargetKeepsMissingError() = runTest {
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

    // ts06：有草稿时切换编辑需经放弃确认；取消弹窗保留草稿，取消编辑清空输入。
    @Test
    fun ts06Discard() = runTest {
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
    @Test
    fun whitespaceDraftNeedsConfirmation() = runTest {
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
    @Test
    fun closedStoreDoesNotReplaceDraft() = runTest {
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
    @Test
    fun ts07Reselect() = runTest {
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
    @Test
    fun ts08Delete() = runTest {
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
    @Test
    fun ts09MissingAndOwnDelete() = runTest {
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
}

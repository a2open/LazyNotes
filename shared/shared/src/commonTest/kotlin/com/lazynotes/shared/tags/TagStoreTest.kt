@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.tags

import com.lazynotes.shared.ViewState
import com.lazynotes.shared.notes.*
import com.lazynotes.shared.timeline.FakeNotes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*

internal class FakeTags : TagRepository {
    val items = MutableStateFlow(listOf(TagCount("a", "Work", 1), TagCount("b", "灵感", 2)))
    var result: TagResult = TagResult.Saved
    val counts = mutableListOf<Int>()
    override fun observeTags() = items
    override suspend fun renameTag(id: String, name: String) = result
    override suspend fun deleteTag(id: String, expectedCount: Int): TagResult {
        counts += expectedCount
        return result
    }
}

class TagStoreTest {
    // 首次失败用整页重试，已有内容时保留原列表，恢复后允许最后一个标签消失。
    @Test
    fun managementListReadRecovery() = runTest {
        val tags = FakeTags()
        val interruption = CompletableDeferred<Unit>()
        var attempts = 0
        val repo = object : TagRepository by tags {
            override fun observeTags() = flow {
                attempts++
                if (attempts == 1) error("首次读取失败")
                emit(tags.items.value)
                interruption.await()
                if (attempts == 2) error("订阅中断")
            }
        }
        val store = TagManagementStore(backgroundScope) { repo }
        val state = store.state
        assertEquals(ViewState.Loading, state.value.viewState)
        runCurrent()
        assertEquals(ViewState.Failure, state.value.viewState)
        assertFalse(state.value.showReadErrorBanner)
        store.retryRead()
        store.retryRead()
        assertEquals(ViewState.Loading, state.value.viewState)
        runCurrent()
        val loaded = state.value
        assertEquals(2, attempts)
        assertEquals(ViewState.Success, loaded.viewState)
        assertEquals(listOf(TagItem("a", "Work", 1), TagItem("b", "灵感", 2)), loaded.tags)

        interruption.complete(Unit)
        runCurrent()
        assertEquals(ViewState.Success, state.value.viewState)
        assertTrue(state.value.showReadErrorBanner)
        assertTrue(state.value.sharesTagsWith(loaded))
        tags.items.value = emptyList()
        store.retryRead()
        assertTrue(state.value.loading)
        assertTrue(state.value.sharesTagsWith(loaded))
        runCurrent()
        assertEquals(ViewState.Empty, state.value.viewState)
        assertFalse(state.value.showReadErrorBanner)
        assertFalse(state.value.sharesTagsWith(loaded))
        store.close()
    }

    // L01：去重后第十个标签可见，移除后才允许一次事务。
    @Test
    fun oversizedSelection() = runTest {
        val fake = FakeNotes().apply { noteTagsById = mapOf("n" to emptyList()) }
        var writes = 0
        val notes = object : NoteRepository by fake {
            override suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult {
                assertEquals(9, choices.size)
                writes++
                return TagResult.Saved
            }
        }
        val editor = NoteTagEditorStore(backgroundScope, "n", { FakeTags() }, { notes })
        runCurrent()
        repeat(10) { editor.addTag("tag$it") }
        editor.addTag("TAG1")
        editor.save()
        runCurrent()
        assertEquals(0, writes)
        assertEquals(10, editor.state.value.selectedTags.size)
        editor.removeNewTag("tag9")
        editor.save()
        runCurrent()
        assertEquals(1, writes)
        editor.close()
    }

    // ST03：弹窗打开后读取中断，重试期间防止误提交，恢复后保留改名输入和删除数量。
    @Test
    fun confirmAfterReadRecovery() = runTest {
        for (rename in listOf(true, false)) {
            val tags = FakeTags()
            val fail = CompletableDeferred<Unit>()
            var first = true
            val repo = object : TagRepository by tags {
                override fun observeTags() = flow {
                    emit(tags.items.value)
                    if (first) {
                        first = false
                        fail.await()
                        error("读取中断")
                    }
                }
            }
            val store = TagManagementStore(backgroundScope) { repo }
            runCurrent()
            if (rename) {
                store.requestRename("a")
                store.updateName("项目")
            } else store.requestDelete("a")
            assertTrue(store.state.value.canConfirm)
            fail.complete(Unit)
            runCurrent()
            assertFalse(store.state.value.canConfirm)
            store.confirmRename()
            store.confirmDelete()
            assertFalse(store.state.value.writing)
            store.retryRead()
            assertFalse(store.state.value.canConfirm)
            runCurrent()
            assertTrue(store.state.value.canConfirm)
            if (rename) assertEquals("项目", store.state.value.dialog?.renameInput)
            else assertEquals(1, store.state.value.dialog?.tag?.count)
            if (rename) store.confirmRename() else store.confirmDelete()
            assertFalse(store.state.value.canConfirm)
            runCurrent()
            assertNull(store.state.value.dialog)
            store.close()
        }
    }

    // ST02：其他页面先创建了同名标签，临时名称与后续手动输入都应复用它，且 addTag 返回值准确指示是否可清空输入。
    @Test
    fun reuseNameAfterRefresh() = runTest {
        val tags = FakeTags()
        val notes = FakeNotes().apply { noteTagsById = mapOf("n" to emptyList()) }
        val editor = NoteTagEditorStore(backgroundScope, "n", { tags }, { notes })
        runCurrent()
        assertFalse(editor.addTag("a b"))
        assertEquals(TagError.InvalidName, editor.state.value.error)
        assertFalse(editor.addTag("wo\uFEFFrk"))
        assertEquals(TagError.InvalidName, editor.state.value.error)
        assertTrue(editor.state.value.selectedTags.isEmpty())
        assertTrue(editor.addTag("bike"))
        assertNull(editor.state.value.error)
        assertNull(editor.state.value.selectedTags.single().id)
        tags.items.value += TagCount("c", "Bike", 1)
        runCurrent()
        assertEquals("c", editor.state.value.selectedTags.single().id)
        editor.toggleTag("c")
        assertTrue(editor.addTag("BIKE"))
        assertEquals("c", editor.state.value.selectedTags.single().id)
        // 已选同名标签仍返回 true，便于 UI 清空输入。
        assertTrue(editor.addTag("bike"))
        editor.close()
    }

    // 目标笔记不存在时返回 MissingNote 且不标 readFailed；初始读取失败后重试可正常载入标签。
    @Test
    fun editorMissingNoteAndInitialRetry() = runTest {
        val tags = FakeTags()
        val missingEditor =
            NoteTagEditorStore(backgroundScope, "missing", { tags }, { FakeNotes() })
        runCurrent()
        assertFalse(missingEditor.state.value.loading)
        assertFalse(missingEditor.state.value.readFailed)
        assertEquals(TagError.MissingNote, missingEditor.state.value.error)
        assertFalse(missingEditor.addTag("新"))
        missingEditor.close()

        var failOnce = true
        val notes = object : NoteRepository by FakeNotes() {
            override suspend fun noteTags(id: String): List<Tag>? {
                if (failOnce) {
                    failOnce = false
                    error("读取失败")
                }
                return listOf(Tag("a", "Work"))
            }
        }
        val retryEditor = NoteTagEditorStore(backgroundScope, "n", { tags }, { notes })
        runCurrent()
        assertFalse(retryEditor.state.value.loading)
        assertTrue(retryEditor.state.value.readFailed)
        retryEditor.retryRead()
        runCurrent()
        assertFalse(retryEditor.state.value.loading)
        assertFalse(retryEditor.state.value.readFailed)
        assertEquals(listOf("a"), retryEditor.state.value.selectedTags.map { it.id })
        retryEditor.close()
    }

    // ST02：取消不写入，失败保留选择，迟到保存不能复活已删除的笔记。
    @Test
    fun editor() = runTest {
        val tags = FakeTags()
        val writes = mutableListOf<List<TagChoice>>()
        val notes = object : NoteRepository by FakeNotes() {
            override suspend fun noteTags(id: String): List<Tag>? = listOf(Tag("a", "Work"))
            override suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult {
                writes.add(choices)
                check(writes.size > 1)
                return TagResult.MissingNote
            }
        }

        fun open() = NoteTagEditorStore(backgroundScope, "n", { tags }, { notes })
        val cancelled = open()
        runCurrent()
        cancelled.toggleTag("a")
        cancelled.close()
        cancelled.save()
        val store = open()
        runCurrent()
        store.addTag("work")
        store.addTag("新")
        store.toggleTag("b")
        store.save()
        store.save()
        runCurrent()
        assertEquals(TagError.WriteFailed, store.state.value.error)
        assertEquals(listOf("Work", "新", "灵感"), store.state.value.selectedTags.map { it.name })
        assertEquals(1, writes.size)
        store.save()
        runCurrent()
        assertEquals(writes.first(), writes.last())
        assertEquals(TagError.MissingNote, store.state.value.error)
        store.close()
        runCurrent()
        assertEquals(0, tags.items.subscriptionCount.value)
    }

    // 改名失败后保留原输入。重试时不能切换目标，目标已被删除则退出弹窗并提示。
    @Test
    fun renameRetryAfterWriteFailure() = runTest {
        val tags = FakeTags()
        val writes = mutableListOf<Pair<String, String>>()
        val repo = object : TagRepository by tags {
            override suspend fun renameTag(id: String, name: String): TagResult {
                writes += id to name
                if (writes.size == 1) error("写入失败")
                return TagResult.MissingTag
            }
        }
        val store = TagManagementStore(backgroundScope) { repo }
        val state = store.state
        runCurrent()
        val loaded = state.value
        store.requestRename("a")
        assertEquals("Work", state.value.dialog?.renameInput)
        store.updateName(" 项目 ")
        store.confirmRename()
        runCurrent()
        assertEquals(TagError.WriteFailed, state.value.error)
        assertEquals(" 项目 ", state.value.dialog?.renameInput)
        assertTrue(state.value.canConfirm)
        assertTrue(state.value.sharesTagsWith(loaded))

        store.confirmRename()
        store.confirmRename()
        store.dismiss()
        store.requestDelete("b")
        assertTrue(state.value.writing)
        assertEquals(TagDialogKind.Rename, state.value.dialog?.kind)
        runCurrent()
        assertEquals(listOf("a" to "项目", "a" to "项目"), writes)
        assertNull(state.value.dialog)
        assertEquals(TagError.MissingTag, state.value.error)
        store.requestDelete("b")
        assertNull(state.value.error)
        store.close()
    }

    // ST03：本地校验与仓储重名冲突都应保留输入，允许修改后重试。
    @Test
    fun renameKeepsInvalidOrConflictingInput() = runTest {
        val tags = FakeTags()
        val store = TagManagementStore(backgroundScope) { tags }
        runCurrent()
        store.requestRename("b")
        store.updateName("wo\uFEFFrk")
        store.confirmRename()
        assertEquals(TagError.InvalidName, store.state.value.error)
        assertEquals("wo\uFEFFrk", store.state.value.dialog?.renameInput)
        store.updateName("WORK")
        tags.result = TagResult.NameConflict
        store.confirmRename()
        runCurrent()
        assertEquals(TagError.NameConflict, store.state.value.error)
        assertEquals("WORK", store.state.value.dialog?.renameInput)
        store.dismiss()
        assertNull(store.state.value.dialog)
        assertNull(store.state.value.error)
        store.close()
    }

    @Test
    fun dismissedDeletionIgnoresLateConfirmation() = runTest {
        val tags = FakeTags()
        val store = TagManagementStore(backgroundScope) { tags }
        runCurrent()
        store.requestDelete("a")
        assertEquals(TagDialogKind.Delete, store.state.value.dialog?.kind)
        store.dismiss()
        store.confirmDelete()
        runCurrent()
        assertTrue(tags.counts.isEmpty())
        assertNull(store.state.value.dialog)
        store.close()
    }

    // ST03：列表刷新不改变用户确认过的数量，仓储返回最新数量后必须再次确认。
    @Test
    fun deletionRequiresReconfirmationAfterCountChange() = runTest {
        val tags = FakeTags()
        val store = TagManagementStore(backgroundScope) { tags }
        runCurrent()
        store.requestDelete("a")
        tags.items.value = listOf(TagCount("a", "Work", 4))
        runCurrent()
        tags.result = TagResult.CountChanged(4)
        store.confirmDelete()
        store.confirmDelete()
        runCurrent()
        assertEquals(listOf(1), tags.counts)
        assertEquals(TagError.CountChanged, store.state.value.error)
        assertEquals(4, store.state.value.dialog?.tag?.count)
        assertTrue(store.state.value.canConfirm)
        tags.result = TagResult.Saved
        store.confirmDelete()
        runCurrent()
        assertEquals(listOf(1, 4), tags.counts)
        assertNull(store.state.value.dialog)
        store.close()
    }
}

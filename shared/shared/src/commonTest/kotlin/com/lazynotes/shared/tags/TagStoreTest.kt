@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.*
import com.lazynotes.shared.timeline.FakeNotes
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.NoteTag
import kotlinx.coroutines.flow.MutableStateFlow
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
    // ST02：其他页面先创建了同名标签，临时名称与后续手动输入都应复用它。
    @Test fun reuseNameAfterRefresh() = runTest {
        val tags = FakeTags()
        val editor = NoteTagEditorStore(backgroundScope, NoteRow("n", "正文", 1, null), { tags }, { FakeNotes() })
        runCurrent()
        editor.addTag("bike")
        assertNull(editor.state.value.selected.single().id)
        tags.items.value += TagCount("c", "Bike", 1)
        runCurrent()
        assertEquals("c", editor.state.value.selected.single().id)
        editor.toggleTag("c")
        editor.addTag("BIKE")
        assertEquals("c", editor.state.value.selected.single().id)
        editor.close()
    }

    // ST02：取消不写入，失败保留选择，迟到保存不能复活已删除的笔记。
    @Test fun editor() = runTest {
        val tags = FakeTags()
        val writes = mutableListOf<List<TagChoice>>()
        val notes = object : NoteRepository by FakeNotes() {
            override suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult {
                writes.add(choices)
                check(writes.size > 1)
                return TagResult.MissingNote
            }
        }
        val row = NoteRow("n", "正文", 1, null, tags = listOf(NoteTag("a", "Work")))
        fun open() = NoteTagEditorStore(backgroundScope, row, { tags }, { notes })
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
        assertEquals(listOf("Work", "新", "灵感"), store.state.value.selected.map { it.name })
        assertEquals(1, writes.size)
        store.save()
        runCurrent()
        assertEquals(writes.first(), writes.last())
        assertEquals(TagError.MissingNote, store.state.value.error)
        store.close()
        runCurrent()
        assertEquals(0, tags.items.subscriptionCount.value)
    }

    // ST03：列表刷新不改变用户确认过的数量，仓储返回最新数量后必须再次确认。
    @Test fun management() = runTest {
        val tags = FakeTags()
        val store = TagManagementStore(backgroundScope) { tags }
        runCurrent()
        store.requestRename("b")
        store.updateName("WORK")
        tags.result = TagResult.NameConflict
        store.confirm()
        runCurrent()
        assertEquals(TagError.NameConflict, store.state.value.error)
        assertEquals("WORK", store.state.value.name)
        store.dismiss()
        store.requestDelete("a")
        store.dismiss()
        store.confirm()
        assertTrue(tags.counts.isEmpty())
        store.requestDelete("a")
        tags.items.value = listOf(TagCount("a", "Work", 4))
        runCurrent()
        tags.result = TagResult.CountChanged(4)
        store.confirm()
        store.confirm()
        runCurrent()
        assertEquals(listOf(1), tags.counts)
        assertEquals(4, store.state.value.deleting?.count)
        tags.result = TagResult.Saved
        store.confirm()
        runCurrent()
        assertEquals(listOf(1, 4), tags.counts)
        assertNull(store.state.value.deleting)
        store.close()
    }
}

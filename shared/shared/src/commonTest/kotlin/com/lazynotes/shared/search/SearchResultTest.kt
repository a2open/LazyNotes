package com.lazynotes.shared.search

import com.lazynotes.shared.timeline.NoteTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class SearchResultTest {
    // 重新查询会创建全新的标签实例，内容一致时整行仍应相等。
    @Test
    fun equalSnapshots() {
        fun snapshot() = SearchResult("n", "正文", 1L, listOf(NoteTag("a", "工作")))
        val first = snapshot()
        val second = snapshot()
        assertNotSame(first, second)
        assertNotSame(first.tags.first(), second.tags.first())
        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    // 防抖期间沿用原数组，重新查询后即使内容相同也应识别新引用。
    @Test
    fun sharesResultsOnlyByReference() {
        val row = SearchResult("n", "正文", 1L, emptyList())
        val state = SearchState(results = listOf(row))
        assertTrue(state.copy(keyword = "正").sharesResultsWith(state))
        assertFalse(state.copy(results = listOf(row)).sharesResultsWith(state))
    }

    // 连续输入无需重读标签选择，切换标签后必须替换缓存。
    @Test
    fun sharesSelectionOnlyByReference() {
        val state = SearchState(selectedIds = listOf("a"))
        assertTrue(state.copy(keyword = "设计").sharesSelectionWith(state))
        assertFalse(state.copy(selectedIds = listOf("a")).sharesSelectionWith(state))
        assertFalse(state.copy(selectedIds = emptyList()).sharesSelectionWith(state))
    }

    // 同一笔记的显示内容、标签身份或顺序发生变化时，必须允许更新。
    @Test
    fun changedSnapshot() {
        val first = NoteTag("a", "工作")
        val second = NoteTag("b", "灵感")
        val row = SearchResult("n", "正文", 1L, listOf(first, second))
        assertNotEquals(row, row.copy(id = "other"))
        assertNotEquals(row, row.copy(body = "修改"))
        assertNotEquals(row, row.copy(createdAtMs = 2L))
        assertNotEquals(row, row.copy(tags = listOf(second, first)))
        assertNotEquals(row, row.copy(tags = listOf(first.copy(name = "项目"), second)))
        assertNotEquals(row, row.copy(tags = listOf(first.copy(id = "c"), second)))
    }
}

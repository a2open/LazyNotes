package com.lazynotes.shared

import com.lazynotes.shared.search.SearchResult
import com.lazynotes.shared.search.SearchState
import com.lazynotes.shared.tags.NoteTagEditorState
import com.lazynotes.shared.tags.TagError
import com.lazynotes.shared.tags.TagItem
import com.lazynotes.shared.tags.TagManagementState
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.TimelineError
import com.lazynotes.shared.timeline.TimelineState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ViewStateTest {
    // 时间线状态：区分首屏加载、空列表读错、空态、写错不误判读错以及旧数据读错横幅。
    @Test
    fun timelineViewState() {
        val row = NoteRow("n1", "正文", 1L, "09:00")

        val loading = TimelineState(loading = true)
        assertEquals(ViewState.Loading, loading.viewState)
        assertFalse(loading.showReadErrorBanner)

        val readFailed = TimelineState(loading = false, readFailed = true)
        assertEquals(ViewState.Failure, readFailed.viewState)
        assertFalse(readFailed.showReadErrorBanner)

        val writeFailedEmpty =
            TimelineState(loading = false, actionError = TimelineError.WriteFailed)
        assertEquals(ViewState.Empty, writeFailedEmpty.viewState)
        assertFalse(writeFailedEmpty.showReadErrorBanner)

        val empty = TimelineState(loading = false)
        assertEquals(ViewState.Empty, empty.viewState)
        assertFalse(empty.showReadErrorBanner)

        val populated = TimelineState(rows = listOf(row), loading = false)
        assertEquals(ViewState.Success, populated.viewState)
        assertFalse(populated.showReadErrorBanner)

        val reloadingWithStale = TimelineState(rows = listOf(row), loading = true)
        assertEquals(ViewState.Success, reloadingWithStale.viewState)
        assertFalse(reloadingWithStale.showReadErrorBanner)

        val failedWithStale = TimelineState(rows = listOf(row), loading = false, readFailed = true)
        assertEquals(ViewState.Success, failedWithStale.viewState)
        assertTrue(failedWithStale.showReadErrorBanner)
    }

    // 检索状态：标签订阅失败时不判为空态，有旧结果时读错保持列表并展示重试横幅。
    @Test
    fun searchViewState() {
        val result = SearchResult("n1", "正文", 1L, emptyList())

        assertEquals(ViewState.Loading, SearchState(loading = true).viewState)
        assertEquals(ViewState.Failure, SearchState(loading = false, readFailed = true).viewState)
        assertEquals(ViewState.Empty, SearchState(loading = false).viewState)
        assertEquals(ViewState.Success, SearchState(loading = false, tagsFailed = true).viewState)

        val failedWithStale =
            SearchState(results = listOf(result), loading = false, readFailed = true)
        assertEquals(ViewState.Success, failedWithStale.viewState)
        assertTrue(failedWithStale.showReadErrorBanner)
    }

    // 标签管理状态：空列表仅在加载成功时视为 Empty，有旧标签时读错保留列表并展示横幅。
    @Test
    fun tagManagementViewState() {
        val tag = TagItem("t1", "工作", 2)

        assertEquals(ViewState.Loading, TagManagementState(loading = true).viewState)
        assertFalse(TagManagementState(loading = true).isEmpty)

        assertEquals(
            ViewState.Failure,
            TagManagementState(loading = false, readFailed = true).viewState
        )
        assertFalse(TagManagementState(loading = false, readFailed = true).isEmpty)

        val empty = TagManagementState(loading = false)
        assertEquals(ViewState.Empty, empty.viewState)
        assertTrue(empty.isEmpty)

        val failedWithStale =
            TagManagementState(tags = listOf(tag), loading = false, readFailed = true)
        assertEquals(ViewState.Success, failedWithStale.viewState)
        assertTrue(failedWithStale.showReadErrorBanner)
    }

    // 笔记标签编辑器状态：暂无已有标签时仍可新建输入，因此停留在 Success 而非 Empty。
    @Test
    fun noteTagEditorViewState() {
        assertEquals(ViewState.Loading, NoteTagEditorState(emptyList(), loading = true).viewState)
        assertEquals(
            ViewState.Failure,
            NoteTagEditorState(emptyList(), loading = false, readFailed = true).viewState
        )
        assertEquals(ViewState.Success, NoteTagEditorState(emptyList(), loading = false).viewState)
        assertEquals(
            ViewState.Success,
            NoteTagEditorState(
                emptyList(),
                loading = false,
                error = TagError.MissingNote
            ).viewState,
        )
    }
}

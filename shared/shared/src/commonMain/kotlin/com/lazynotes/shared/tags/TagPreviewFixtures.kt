package com.lazynotes.shared.tags

import com.lazynotes.shared.timeline.NoteTag

/**
 * 供 Android `@Preview` 与 iOS `#Preview` 复用的标签编辑与管理虚构状态。
 * 不打开 Room 数据库，也不参与正式业务流程。
 */
object TagPreviewFixtures {
    private fun sampleTags(): List<TagItem> = listOf(
        TagItem("tag-1", "工作", 6),
        TagItem("tag-2", "灵感", 3),
        TagItem("tag-3", "户外骑行与周末探索路线规划超长标签", 2),
        TagItem("tag-4", "咖啡", 1),
    )

    /** 含已有选择、未保存新标签与超长标签的编辑器状态。 */
    fun editorPopulated(): NoteTagEditorState = NoteTagEditorState(
        selectedTags = listOf(
            NoteTag("tag-1", "工作"),
            NoteTag(null, "待整理"),
        ),
        availableTags = sampleTags(),
        loading = false,
    )

    /** 超限时仍可逐个移除新标签。 */
    fun editorOverLimit() = editorPopulated().copy(
        selectedTags = (1..10).map { NoteTag(null, "标签$it") },
    )

    /** 编辑器非法名称错误状态。 */
    fun editorInvalidName(): NoteTagEditorState =
        editorPopulated().copy(error = TagError.InvalidName)

    /** 编辑器加载中状态。 */
    fun editorLoading(): NoteTagEditorState = editorPopulated().copy(loading = true)

    /** 编辑器保存中状态。 */
    fun editorWriting(): NoteTagEditorState = editorPopulated().copy(writing = true)

    /** 编辑器暂无已有标签状态。 */
    fun editorEmpty(): NoteTagEditorState = NoteTagEditorState(
        selectedTags = emptyList(),
        availableTags = emptyList(),
        loading = false,
    )

    /** 编辑器目标笔记已不存在状态。 */
    fun editorMissingNote(): NoteTagEditorState =
        editorPopulated().copy(error = TagError.MissingNote)

    /** 编辑器读取失败状态。 */
    fun editorReadFailed(): NoteTagEditorState = NoteTagEditorState(
        selectedTags = listOf(NoteTag("tag-1", "工作")),
        loading = false,
        readFailed = true,
    )

    /** 标签管理空态。 */
    fun managementEmpty(): TagManagementState = TagManagementState(loading = false)

    /** 标签管理常规列表状态。 */
    fun managementPopulated(): TagManagementState = TagManagementState(
        tags = sampleTags(),
        loading = false,
    )

    /** 标签管理重名冲突状态。 */
    fun managementRenameConflict(): TagManagementState = TagManagementState(
        tags = sampleTags(),
        loading = false,
        dialog = TagManagementDialog(
            TagDialogKind.Rename,
            sampleTags().first(),
            renameInput = "灵感"
        ),
        error = TagError.NameConflict,
    )

    /** 标签管理删除确认状态。 */
    fun managementDeleteConfirmation(): TagManagementState = TagManagementState(
        tags = sampleTags(),
        loading = false,
        dialog = TagManagementDialog(TagDialogKind.Delete, TagItem("tag-1", "工作", 2)),
    )

    /** 标签管理读取失败状态。 */
    fun managementReadFailed(): TagManagementState = TagManagementState(
        loading = false,
        readFailed = true,
    )
}

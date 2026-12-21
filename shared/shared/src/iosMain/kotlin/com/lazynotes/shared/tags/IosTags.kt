package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.timeline.NoteRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Swift 标签入口，主执行器创建，页面释放时关闭。 */
object IosTags {
    /** 创建标签管理会话。 */
    fun createManagement(): TagManagementStore =
        TagManagementStore(CoroutineScope(Dispatchers.Main.immediate), ::notesRepository)

    /** 为已提交的行创建临时选择会话。 */
    fun createEditor(row: NoteRow): NoteTagEditorStore =
        NoteTagEditorStore(CoroutineScope(Dispatchers.Main.immediate), row, ::notesRepository, ::notesRepository)
}

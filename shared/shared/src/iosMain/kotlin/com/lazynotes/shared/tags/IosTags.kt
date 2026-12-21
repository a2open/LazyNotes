package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.notesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Swift 标签入口，主执行器创建，页面释放时关闭。 */
object IosTags {
    /** 创建标签管理会话。 */
    fun createManagement(): TagManagementStore =
        TagManagementStore(CoroutineScope(Dispatchers.Main.immediate), ::notesRepository)

    /** 按 [noteId] 创建标签编辑临时会话。 */
    fun createEditor(noteId: String): NoteTagEditorStore =
        NoteTagEditorStore(CoroutineScope(Dispatchers.Main.immediate), noteId, ::notesRepository, ::notesRepository)
}

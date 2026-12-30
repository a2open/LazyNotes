package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import com.lazynotes.shared.account.AccountState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Swift 标签入口，主执行器创建，页面释放时关闭。 */
object IosTags {
    /** 创建标签管理会话。 */
    fun createManagement(account: AccountState?): TagManagementStore =
        TagManagementStore(
            CoroutineScope(Dispatchers.Main.immediate),
            { notesRepository(account.noteSpace()) }
        )

    /** 按 [noteId] 创建标签编辑临时会话。 */
    fun createEditor(noteId: String, account: AccountState?): NoteTagEditorStore =
        NoteTagEditorStore(
            CoroutineScope(Dispatchers.Main.immediate),
            noteId,
            { notesRepository(account.noteSpace()) },
            { notesRepository(account.noteSpace()) }
        )
}

package com.lazynotes.shared.tags

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Swift 标签入口，主执行器创建，页面释放时关闭。 */
object IosTags {
    /** 创建标签管理会话。 */
    fun createManagement(accountStore: AccountStore?): TagManagementStore {
        val space = accountStore?.state?.value.noteSpace()
        return TagManagementStore(
            CoroutineScope(Dispatchers.Main.immediate),
            { notesRepository(space) }
        )
    }

    /** 按 [noteId] 创建标签编辑临时会话。 */
    fun createEditor(noteId: String, accountStore: AccountStore?): NoteTagEditorStore {
        val space = accountStore?.state?.value.noteSpace()
        return NoteTagEditorStore(
            CoroutineScope(Dispatchers.Main.immediate),
            noteId,
            { notesRepository(space) },
            { notesRepository(space) }
        )
    }
}

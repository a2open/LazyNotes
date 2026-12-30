package com.lazynotes.shared.tags

import android.content.Context
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import com.lazynotes.shared.account.AccountState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 标签管理与首页共用进程仓储，生命周期绑定管理页。 */
fun createTagManagementStore(
    context: Context,
    parent: CoroutineScope,
    account: AccountState? = null
): TagManagementStore {
    val app = context.applicationContext
    return TagManagementStore(CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate)) {
        notesRepository(app, account.noteSpace())
    }
}

/** 按 [noteId] 创建标签编辑会话，关闭时释放。 */
fun createNoteTagEditorStore(
    context: Context,
    parent: CoroutineScope,
    noteId: String,
    account: AccountState? = null
): NoteTagEditorStore {
    val app = context.applicationContext
    return NoteTagEditorStore(
        CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        noteId,
        { notesRepository(app, account.noteSpace()) },
        { notesRepository(app, account.noteSpace()) },
    )
}

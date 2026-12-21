package com.lazynotes.shared.tags

import android.content.Context
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.timeline.NoteRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 标签管理与首页共用进程仓储，生命周期绑定管理页。 */
fun createTagManagementStore(context: Context, parent: CoroutineScope): TagManagementStore {
    val app = context.applicationContext
    return TagManagementStore(CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate)) {
        notesRepository(app)
    }
}

/** 已保存笔记的标签弹窗关闭时释放编辑会话。 */
fun createNoteTagEditorStore(context: Context, parent: CoroutineScope, row: NoteRow): NoteTagEditorStore {
    val app = context.applicationContext
    return NoteTagEditorStore(
        CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate), row,
        { notesRepository(app) }, { notesRepository(app) },
    )
}

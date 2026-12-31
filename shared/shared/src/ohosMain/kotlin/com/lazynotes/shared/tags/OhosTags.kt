package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 主线程创建标签管理会话，与时间线共用游客空间，只统计已保存的关联。 */
@KNExportFunction
fun createTagManagementStore(): TagManagementStore =
    TagManagementStore(CoroutineScope(Dispatchers.Main.immediate)) {
        notesRepository(NoteSpace.Guest)
    }

/** 主线程交付标签快照，首帧可能同步到达。隐藏时取消订阅，出栈时关闭会话。 */
@KNExportFunction
fun observeTagManagement(
    store: TagManagementStore,
    observer: (TagManagementState) -> Unit,
): FlowSubscription = store.state.observe(store.scope, observer)

/** 主线程按已保存笔记 ID 创建独立编辑会话，取消时关闭即可丢弃选择。 */
@KNExportFunction
fun createNoteTagEditorStore(noteId: String): NoteTagEditorStore =
    NoteTagEditorStore(
        CoroutineScope(Dispatchers.Main.immediate),
        noteId,
        tags = { notesRepository(NoteSpace.Guest) },
        notes = { notesRepository(NoteSpace.Guest) },
    )

/** 主线程交付编辑快照，恢复订阅时可能同步收到保存成功状态。 */
@KNExportFunction
fun observeNoteTagEditor(
    store: NoteTagEditorStore,
    observer: (NoteTagEditorState) -> Unit,
): FlowSubscription = store.state.observe(store.scope, observer)

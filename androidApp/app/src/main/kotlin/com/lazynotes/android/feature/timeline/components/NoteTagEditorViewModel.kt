package com.lazynotes.android.feature.timeline.components

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lazynotes.shared.tags.NoteTagEditorState
import com.lazynotes.shared.tags.NoteTagEditorStore
import com.lazynotes.shared.tags.createNoteTagEditorStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 单条笔记标签编辑会话持有者：绑定到所属导航条目的 [viewModelScope]，
 * 旋转屏幕时按 `sessionKey` 保留未保存选择；关闭弹窗时显式释放 [store]，避免积累空会话。
 */
class NoteTagEditorViewModel(application: Application) : AndroidViewModel(application) {
    private var activeSessionKey: String? = null
    private var store: NoteTagEditorStore? = null
    private var stateJob: Job? = null
    private val mutableState = MutableStateFlow<NoteTagEditorState?>(null)

    /** 当前活跃会话的状态；弹窗尚未打开或已关闭时为 null。 */
    val state: StateFlow<NoteTagEditorState?> = mutableState.asStateFlow()

    /** 仅在会话键变化时重建 [store]，配置变更后沿用原编辑进度。 */
    fun open(noteId: String, sessionKey: String) {
        if (activeSessionKey == sessionKey && store != null) return
        closeSession()
        val created = createNoteTagEditorStore(getApplication(), viewModelScope, noteId)
        activeSessionKey = sessionKey
        store = created
        stateJob = viewModelScope.launch {
            created.state.collect { mutableState.value = it }
        }
    }

    /** 结束当前弹窗会话并取消订阅与写入，下次打开会创建全新的 [NoteTagEditorStore]。 */
    fun closeSession() {
        stateJob?.cancel()
        stateJob = null
        store?.close()
        store = null
        activeSessionKey = null
        mutableState.value = null
    }

    fun toggleTag(id: String) { store?.toggleTag(id) }
    fun addTag(name: String): Boolean = store?.addTag(name) ?: false
    fun removeNewTag(name: String) { store?.removeNewTag(name) }
    fun save() { store?.save() }
    fun retryRead() { store?.retryRead() }

    override fun onCleared() {
        closeSession()
    }

    companion object {
        /** 同一导航条目下复用单个槽位，关闭时释放会话，避免反复打开产生残留实例。 */
        const val VIEW_MODEL_KEY = "note-tag-editor"
    }
}

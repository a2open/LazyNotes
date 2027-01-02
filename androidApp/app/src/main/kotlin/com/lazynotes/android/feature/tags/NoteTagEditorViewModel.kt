package com.lazynotes.android.feature.tags

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lazynotes.android.core.state.findAccountStore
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
 * 旋转屏幕时保留同一笔记的未保存选择；关闭弹窗时释放 [store]，再次打开时重新读取。
 */
class NoteTagEditorViewModel(application: Application) : AndroidViewModel(application) {
    private var activeNoteId: String? = null
    private var store: NoteTagEditorStore? = null
    private var stateJob: Job? = null
    private val mutableState = MutableStateFlow<NoteTagEditorState?>(null)

    /** 当前活跃会话的状态；弹窗尚未打开或已关闭时为 null。 */
    val state: StateFlow<NoteTagEditorState?> = mutableState.asStateFlow()

    /** 同一笔记的编辑会话仍在时复用 [store]，切换笔记或关闭后重开时重新创建。 */
    fun open(noteId: String) {
        if (activeNoteId == noteId && store != null) return
        closeSession()
        val created = createNoteTagEditorStore(
            getApplication(),
            viewModelScope,
            noteId,
            getApplication<Application>().findAccountStore()?.state?.value
        )
        activeNoteId = noteId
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
        activeNoteId = null
        mutableState.value = null
    }

    fun toggleTag(id: String) {
        store?.toggleTag(id)
    }

    fun addNewTag(name: String): Boolean = store?.addTag(name) ?: false
    fun removeNewTag(name: String) {
        store?.removeNewTag(name)
    }

    fun save() {
        store?.save()
    }

    fun retryRead() {
        store?.retryRead()
    }

    override fun onCleared() {
        closeSession()
    }
}

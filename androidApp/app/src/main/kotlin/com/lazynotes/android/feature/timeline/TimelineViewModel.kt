package com.lazynotes.android.feature.timeline

import android.app.Application
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lazynotes.android.findAccountStore
import com.lazynotes.shared.account.AccountState
import com.lazynotes.shared.timeline.TimelineState
import com.lazynotes.shared.timeline.TimelineStore
import com.lazynotes.shared.timeline.createTimelineStore
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/** 首页一次性 UI 事件，由当前页面消费。 */
internal sealed interface TimelineUiEvent {
    /** 聚焦底部输入框并显示软键盘。 */
    data object RequestInputFocus : TimelineUiEvent
}

/**
 * 首页时间线的生命周期持有者。
 * 绑定到 [viewModelScope]，在页面销毁（[onCleared]）时显式关闭 [store]；不持久化任何输入草稿。
 */
class TimelineViewModel(application: Application) : AndroidViewModel(application) {
    /** 仅在页面生命周期内保留，配置变化时沿用光标与正文。 */
    val input = TextFieldState()

    private val eventChannel = Channel<TimelineUiEvent>(Channel.BUFFERED)

    /** 页面暂未收集时缓存事件，已消费的事件不会因重组而重放。 */
    internal val uiEvents = eventChannel.receiveAsFlow()

    private val account = application.findAccountStore()
    private val store: TimelineStore = createTimelineStore(application, viewModelScope, account?.state?.value) { text ->
        input.setTextAndPlaceCursorAtEnd(text)
        // 不允许通过撤销把上一条笔记的内容带入当前草稿。
        input.undoState.clearHistory()
        // 重选同一笔记时 editingId 不变，仍需再次唤起键盘。
        if (text.isNotBlank()) eventChannel.trySend(TimelineUiEvent.RequestInputFocus)
    }

    /** 供 Compose 按生命周期收集的只读时间线状态流。 */
    val state: StateFlow<TimelineState> = store.state

    /** 独立订阅进程级账号会话，用于驱动首页标题（自定义昵称）与头像展示。 */
    val accountState: StateFlow<AccountState?> =
        account?.state ?: MutableStateFlow(null)
    private val _editingTagNoteId = MutableStateFlow<String?>(null)
    /** 当前正在编辑标签的笔记 ID，为 `null` 时关闭标签编辑面板。 */
    val editingTagNoteId: StateFlow<String?> = _editingTagNoteId.asStateFlow()

    /** 唤醒当前账号队列，不走本地保存分支。 */
    fun retrySync() { account?.requestNoteSync() }

    /** 重试本地保存，保留原生草稿及光标。 */
    fun retrySave(id: String) = store.retrySave(id)
    fun submitNote() = store.submit(input.text.toString())
    fun requestEdit(id: String) = store.requestEdit(id, hasDraft = input.text.isNotEmpty())
    fun cancelEdit() = store.cancelEdit()
    fun deleteNote(id: String) = store.requestDelete(id)
    fun confirmDiscardDraft() = store.confirm()
    fun dismissDiscardConfirmation() = store.dismiss()
    fun retryRead() = store.retryRead()
    fun locateNote(id: String) = store.locateNote(id)
    fun acknowledgeScroll(id: String) = store.acknowledgeScroll(id)
    fun refreshTime() = store.refreshTime()

    /** 校验目标行仍存在且标签数据齐全后，更新 [editingTagNoteId] 驱动标签编辑面板展示。 */
    fun openTagEditor(noteId: String) {
        val latest = state.value.rows.firstOrNull { it.id == noteId } ?: return
        if (latest.canEditTags) {
            _editingTagNoteId.value = noteId
        }
    }

    /** 关闭标签编辑面板。 */
    fun dismissTagEditor() {
        _editingTagNoteId.value = null
    }

    override fun onCleared() {
        store.close()
        eventChannel.close()
    }
}

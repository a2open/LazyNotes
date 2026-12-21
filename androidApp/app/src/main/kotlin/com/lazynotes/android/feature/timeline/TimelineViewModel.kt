package com.lazynotes.android.feature.timeline

import android.app.Application
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lazynotes.shared.timeline.TimelineState
import com.lazynotes.shared.timeline.TimelineStore
import com.lazynotes.shared.timeline.createTimelineStore
import kotlinx.coroutines.flow.StateFlow

/**
 * 首页时间线的生命周期持有者。
 * 绑定到 [viewModelScope]，在页面销毁（[onCleared]）时显式关闭 [store]；不持久化任何输入草稿。
 */
class TimelineViewModel(application: Application) : AndroidViewModel(application) {
    /** 仅在页面生命周期内保留，配置变化时沿用光标与正文。 */
    val input = TextFieldState()
    private val store: TimelineStore = createTimelineStore(application, viewModelScope) { text ->
        input.setTextAndPlaceCursorAtEnd(text)
        // 不允许通过撤销把上一条笔记的内容带入当前草稿。
        input.undoState.clearHistory()
    }

    /** 供 Compose 按生命周期收集的只读时间线状态流。 */
    val state: StateFlow<TimelineState> = store.state

    /** 重试指定气泡，保留原生草稿及光标。 */
    fun retrySave(id: String) = store.retrySave(id)
    fun submit() = store.submit(input.text.toString())
    fun requestEdit(id: String) = store.requestEdit(id, hasDraft = input.text.isNotEmpty())
    fun cancelEdit() = store.cancelEdit()
    fun requestDelete(id: String) = store.requestDelete(id)
    fun confirm() = store.confirm()
    fun dismiss() = store.dismiss()
    fun retryRead() = store.retryRead()
    fun acknowledgeScroll(sequence: Long) = store.acknowledgeScroll(sequence)
    fun refreshTime() = store.refreshTime()

    override fun onCleared() {
        store.close()
    }
}

package com.lazynotes.android.feature.timeline

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.derivedStateOf
import com.lazynotes.shared.timeline.ComposerFeedback
import com.lazynotes.shared.timeline.composerFeedback

/** 页面持有原生草稿，仅输入区读取正文和反馈，配置变化时保留光标。 */
internal class TimelineDraft(val input: TextFieldState = TextFieldState()) {
    // 两种模式按需计算，复用页面的编辑标志，避免异步同步模式与正文。
    private val creating =
        derivedStateOf { composerFeedback(input.text.toString(), editing = false) }
    private val editing = derivedStateOf { composerFeedback(input.text.toString(), editing = true) }

    /** 同一段纯标签在编辑时按正文校验。 */
    fun feedback(isEditing: Boolean): ComposerFeedback =
        if (isEditing) editing.value else creating.value

    /** Store 回填或清空时阻止撤销恢复上一条笔记。 */
    fun replace(text: String) {
        input.setTextAndPlaceCursorAtEnd(text)
        input.undoState.clearHistory()
    }
}

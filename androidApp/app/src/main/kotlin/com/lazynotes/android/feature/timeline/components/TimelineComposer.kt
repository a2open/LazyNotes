package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.tags.NoteInputStatus
import com.lazynotes.shared.tags.TagInputRules
import com.lazynotes.shared.timeline.TimelinePreviewFixtures

/** 使用页面持有的原生输入状态，普通输入不触发共享层更新。 */
@Composable
internal fun TimelineComposer(
    isEditing: Boolean,
    writing: Boolean,
    confirming: Boolean,
    canWrite: Boolean,
    input: TextFieldState,
    onSubmit: () -> Unit,
    onCancelEdit: () -> Unit,
    inputFocus: FocusRequester = remember { FocusRequester() },
) {
    val colors = LocalTimelineColors.current
    val feedback = remember(input, isEditing) {
        derivedStateOf { composerFeedback(input.text.toString(), isEditing) }
    }.value

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bar)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
        if (isEditing) {
            ComposerEditingBar(
                enabled = !writing && !confirming,
                onCancelEdit = onCancelEdit,
            )
        } else if (feedback.tagsOnly) {
            Text(
                text = "仅标签无法发送，请补充正文",
                color = colors.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            )
        }
        feedback.counter?.let { InputCounter(it, feedback.warning) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ComposerInputField(
                input = input,
                inputFocus = inputFocus,
                isFrozen = writing,
                enabled = !confirming,
                modifier = Modifier.weight(1f),
            )
            // 新建模式下仅在有非空白输入时出现「发送」，纯标签输入时置灰不可点；编辑模式下始终展示「保存」。
            if (feedback.showSubmit) {
                ComposerSubmitButton(
                    isEditing = isEditing,
                    enabled = canWrite && feedback.canSubmit,
                    onSubmit = onSubmit,
                )
            }
        }
    }
}

@Composable
private fun ComposerEditingBar(enabled: Boolean, onCancelEdit: () -> Unit) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "正在编辑", color = colors.highlight, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(
            text = "取消",
            color = colors.muted,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(enabled = enabled, onClick = onCancelEdit)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun ComposerSubmitButton(isEditing: Boolean, enabled: Boolean, onSubmit: () -> Unit) {
    val colors = LocalTimelineColors.current
    Box(
        modifier = Modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.primary)
            .clickable(enabled = enabled, onClick = onSubmit)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isEditing) "保存" else "发送",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** 比较可见反馈，避免正文逐字变化时重组整个输入栏。 */
internal data class ComposerFeedback(
    val showSubmit: Boolean,
    val canSubmit: Boolean,
    val tagsOnly: Boolean,
    val counter: String?,
    val warning: Boolean,
)

/** 同步复用提交校验规则，保留纯标签输入的不可提交提示。 */
internal fun composerFeedback(text: String, isEditing: Boolean): ComposerFeedback {
    val status = TagInputRules.validate(text, isEditing)
    val hasContent = status.hasBody || status.tagCount > 0 || status.hasInvisibleBody
    return ComposerFeedback(
        showSubmit = isEditing || hasContent,
        canSubmit = status.canSubmit,
        tagsOnly = !isEditing && status.tagCount > 0 && !status.hasBody &&
            !status.hasInvisibleBody && !status.hasInvalidTag,
        counter = status.counterText(),
        warning = status.excess > 0 || status.tooManyTags || status.hasInvalidTag || status.hasInvisibleBody,
    )
}

private fun NoteInputStatus.counterText(): String? {
    if (hasInvalidTag) return "标签含不可见字符，请重新输入标签"
    if (hasInvisibleBody) return "正文只有空白或不可见字符，请补充正文"
    if (excess == 0 && tagCount == 0) return null
    return buildString {
        if (excess > 0) {
            append("${bodyCount}/${bodyLimit} 字，超出 ${excess} 字")
        }
        if (tagCount > 0) {
            if (isNotEmpty()) append(" · ")
            append("标签 ${tagCount}/${tagLimit}")
        }
        if (tooManyTags) append("，请移除多余标签")
    }
}

@Composable
private fun InputCounter(summary: String, warning: Boolean) {
    val colors = LocalTimelineColors.current
    Text(
        text = summary,
        fontSize = 12.sp,
        color = if (warning) colors.danger else colors.muted,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 5.dp),
    )
}

@Preview(name = "输入栏超限 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "输入栏超限 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineComposerOverLimitPreview() {
    LazyNotesTheme {
        TimelineComposer(
            isEditing = false, writing = false, confirming = false, canWrite = true,
            input = rememberTextFieldState("字".repeat(1001) + (1..10).joinToString("") { " #标签$it" }),
            onSubmit = {},
            onCancelEdit = {},
        )
    }
}

@Preview(name = "输入栏高度对比 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "输入栏高度对比 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TimelineComposerHeightPreview() {
    LazyNotesTheme {
        Column {
            for (sample in listOf("", "字", "#仅标签", "第一行\n第二行", "正文 #wo\uFEFFrk", " \uFEFF")) {
                TimelineComposer(
                    isEditing = false, writing = false, confirming = false, canWrite = true,
                    input = rememberTextFieldState(sample),
                    onSubmit = {},
                    onCancelEdit = {},
                )
            }
        }
    }
}

@Preview(name = "输入栏编辑态 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "输入栏编辑态 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TimelineComposerEditingPreview() {
    LazyNotesTheme {
        val state = TimelinePreviewFixtures.editing()
        TimelineComposer(
            isEditing = true, writing = false, confirming = false, canWrite = true,
            input = rememberTextFieldState(state.rows.first().body),
            onSubmit = {},
            onCancelEdit = {},
        )
    }
}

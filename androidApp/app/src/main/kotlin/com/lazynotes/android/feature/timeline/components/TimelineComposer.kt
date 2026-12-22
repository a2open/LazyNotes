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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.tags.NoteInputStatus
import com.lazynotes.shared.tags.TagInputRules
import com.lazynotes.shared.timeline.TimelinePreviewFixtures
import com.lazynotes.shared.timeline.TimelineState

// 编辑保存、删除或确认期间冻结正文并保留键盘会话，新增和重试不冻结。
private val freezeInput = InputTransformation { revertAllChanges() }

/** 使用页面持有的原生输入状态，普通输入不触发共享层更新。 */
@Composable
internal fun TimelineComposer(
    state: TimelineState,
    input: TextFieldState,
    onSubmit: () -> Unit,
    onCancelEdit: () -> Unit,
    inputFocus: FocusRequester = remember { FocusRequester() },
) {
    val colors = LocalTimelineColors.current
    // 保留首尾行间距，避免空文本和首个汉字的字体度量改变单行高度。
    val inputStyle = TextStyle(
        color = colors.ink,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )
    val isEditing = state.editingId != null
    val rawText = input.text.toString()
    val hasContent = rawText.isNotBlank()
    val status = remember(rawText, isEditing) { TagInputRules.validate(rawText, isEditing) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bar)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
        if (isEditing) {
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
                        .clickable(enabled = !state.writing && state.confirmation == null, onClick = onCancelEdit)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        } else if (hasContent && !status.hasBody) {
            Text(
                text = "仅标签无法发送，请补充正文",
                color = colors.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            )
        }
        InputCounter(status)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp, max = 124.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(colors.surface)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (input.text.isEmpty()) {
                    // 占位文字跟随输入框尺寸，不参与父布局测量。
                    Text(
                        text = "记下此刻…",
                        style = inputStyle,
                        color = colors.muted,
                        maxLines = 1,
                        modifier = Modifier.matchParentSize().wrapContentHeight(),
                    )
                }
                BasicTextField(
                    state = input,
                    inputTransformation = if (state.writing) freezeInput else null,
                    enabled = state.confirmation == null,
                    textStyle = inputStyle,
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(inputFocus)
                        .semantics { contentDescription = "笔记输入框" },
                )
            }
            // 新建模式下仅在有非空白输入时出现「发送」，纯标签输入时置灰不可点；编辑模式下始终展示「保存」。
            if (isEditing || hasContent) {
                val enabled = state.canWrite && status.canSubmit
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
        }
    }
}

@Composable
private fun InputCounter(status: NoteInputStatus) {
    if (status.excess == 0 && status.tagCount == 0) return
    val colors = LocalTimelineColors.current
    val summary = buildString {
        if (status.excess > 0) {
            append("${status.bodyCount}/${status.bodyLimit} 字，超出 ${status.excess} 字")
        }
        if (status.tagCount > 0) {
            if (isNotEmpty()) append(" · ")
            append("标签 ${status.tagCount}/${status.tagLimit}")
        }
        if (status.tooManyTags) append("，请移除多余标签")
    }
    Text(
        text = summary,
        fontSize = 12.sp,
        color = if (status.excess > 0 || status.tooManyTags) colors.danger else colors.muted,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 5.dp),
    )
}

@Preview(name = "输入栏超限 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "输入栏超限 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimelineComposerOverLimitPreview() {
    LazyNotesTheme {
        TimelineComposer(
            state = TimelinePreviewFixtures.empty(),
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
            for (sample in listOf("", "字", "第一行\n第二行")) {
                TimelineComposer(
                    state = TimelinePreviewFixtures.empty(),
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
            state = state,
            input = rememberTextFieldState(state.rows.first().body),
            onSubmit = {},
            onCancelEdit = {},
        )
    }
}

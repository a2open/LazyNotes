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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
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
    val isEditing = state.editingId != null
    val rawText = input.text.toString()
    val hasContent = rawText.isNotBlank()
    // 仅新建模式且包含 # 时调用共享解析规则判定是否含有正文，编辑模式不解析标签。
    val hasValidBody = if (isEditing) {
        hasContent
    } else {
        hasContent && ('#' !in rawText || TagInputRules.hasNoteBody(rawText))
    }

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
        } else if (hasContent && !hasValidBody) {
            Text(
                text = "仅标签无法发送，请补充正文",
                color = colors.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            )
        }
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
                    Text(text = "记下此刻…", color = colors.muted, fontSize = 16.sp)
                }
                BasicTextField(
                    state = input,
                    inputTransformation = if (state.writing) freezeInput else null,
                    enabled = state.confirmation == null,
                    textStyle = TextStyle(color = colors.ink, fontSize = 16.sp, lineHeight = 22.sp),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(inputFocus)
                        .semantics { contentDescription = "笔记输入框" },
                )
            }
            // 新建模式下仅在有非空白输入时出现「发送」，纯标签输入时置灰不可点；编辑模式下始终展示「保存」。
            if (isEditing || hasContent) {
                val enabled = state.canWrite && hasValidBody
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

@Preview(name = "输入栏空态 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "输入栏空态 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TimelineComposerEmptyPreview() {
    LazyNotesTheme {
        TimelineComposer(
            state = TimelinePreviewFixtures.empty(),
            input = rememberTextFieldState(),
            onSubmit = {},
            onCancelEdit = {},
        )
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

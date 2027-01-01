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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.lazynotes.android.feature.timeline.TimelineDraft
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.timeline.TimelinePreviewFixtures

/**
 * 输入区从原生草稿计算字数和标签反馈，普通输入无需回传 Store。
 *
 * @param isEditing 编辑时始终显示“保存”和取消入口。
 * @param writing 编辑保存或删除时冻结正文并禁用取消编辑。
 * @param confirming 等待确认放弃草稿时禁用输入框和取消编辑。
 * @param canWrite 提交还需通过草稿校验。
 * @param inputFocus 页面可传入此对象，在切换编辑目标时请求焦点。
 */
@Composable
internal fun TimelineComposer(
    isEditing: Boolean,
    writing: Boolean,
    confirming: Boolean,
    canWrite: Boolean,
    draft: TimelineDraft,
    onSubmit: () -> Unit,
    onCancelEdit: () -> Unit,
    inputFocus: FocusRequester = remember { FocusRequester() },
) {
    val colors = LocalTimelineColors.current
    val feedback = draft.feedback(isEditing)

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
                input = draft.input,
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
        Text(
            text = "正在编辑",
            color = colors.highlight,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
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
@Preview(
    name = "输入栏超限 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun TimelineComposerOverLimitPreview() {
    LazyNotesTheme {
        TimelineComposer(
            isEditing = false, writing = false, confirming = false, canWrite = true,
            draft = remember {
                TimelineDraft(TextFieldState("字".repeat(1001) + (1..10).joinToString("") { " #标签$it" }))
            },
            onSubmit = {},
            onCancelEdit = {},
        )
    }
}

@Preview(name = "标签达到上限 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "标签达到上限 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun TimelineComposerTagLimitReachedPreview() {
    LazyNotesTheme {
        TimelineComposer(
            isEditing = false, writing = false, confirming = false, canWrite = true,
            draft = remember {
                TimelineDraft(TextFieldState("正文" + (1..9).joinToString("") { " #标签$it" }))
            },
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
            for (sample in listOf(
                "",
                "字",
                "#仅标签",
                "第一行\n第二行",
                "正文 #wo\uFEFFrk",
                " \uFEFF"
            )) {
                TimelineComposer(
                    isEditing = false, writing = false, confirming = false, canWrite = true,
                    draft = remember(sample) { TimelineDraft(TextFieldState(sample)) },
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
            draft = remember(state) { TimelineDraft(TextFieldState(state.rows.first().body)) },
            onSubmit = {},
            onCancelEdit = {},
        )
    }
}

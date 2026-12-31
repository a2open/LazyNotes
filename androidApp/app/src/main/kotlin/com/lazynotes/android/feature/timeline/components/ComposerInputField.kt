package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

// 编辑保存、删除或确认期间冻结正文并保留键盘会话，新增和重试不冻结。
private val freezeInput = InputTransformation { revertAllChanges() }

/**
 * 多行笔记输入框：冻结时保留焦点并拦截正文修改；无障碍语义标记为“笔记输入框”。
 *
 * @param inputFocus 输入框焦点请求器，用于外部主动请求聚焦。
 * @param isFrozen 是否冻结输入（写入期间拦截正文改动但保留键盘会话）。
 * @param enabled 是否启用输入控件（待确认弹窗展示期间禁用）。
 */
@Composable
internal fun ComposerInputField(
    input: TextFieldState,
    inputFocus: FocusRequester,
    isFrozen: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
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
    Box(
        modifier = modifier
            .heightIn(min = 40.dp, max = 124.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.surface)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val isEmpty = remember(input) { derivedStateOf { input.text.isEmpty() } }
        if (isEmpty.value) {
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
            inputTransformation = if (isFrozen) freezeInput else null,
            enabled = enabled,
            textStyle = inputStyle,
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(inputFocus)
                .semantics { contentDescription = "笔记输入框" },
        )
    }
}

@Preview(name = "笔记输入框 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "笔记输入框 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ComposerInputFieldPreview() {
    LazyNotesTheme {
        Column {
            ComposerInputField(
                input = rememberTextFieldState(),
                inputFocus = remember { FocusRequester() },
                isFrozen = false,
                enabled = true,
            )
            ComposerInputField(
                input = rememberTextFieldState("第一行\n第二行"),
                inputFocus = remember { FocusRequester() },
                isFrozen = true,
                enabled = true,
            )
        }
    }
}

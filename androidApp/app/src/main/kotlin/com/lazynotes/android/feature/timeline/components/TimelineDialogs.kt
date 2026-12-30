package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

/** 切换编辑目标前确认放弃当前输入。 */
@Composable
internal fun TimelineConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        TimelineConfirmationDialogCard(
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}

/** 确认框纯 UI 卡片，脱离 Dialog 窗口便于独立预览。 */
@Composable
private fun TimelineConfirmationDialogCard(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 320.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        contentColor = colors.ink,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "提示",
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "当前输入的内容将丢失，是否继续编辑？",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("取消", color = colors.muted)
                }
                TextButton(onClick = onConfirm) {
                    Text(
                        text = "继续编辑",
                        color = colors.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Preview(name = "放弃草稿弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "放弃草稿弹窗 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun TimelineDiscardConfirmationDialogPreview() {
    LazyNotesTheme {
        Box(
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.38f))
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            TimelineConfirmationDialogCard(
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}

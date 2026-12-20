package com.lazynotes.android.feature.timeline.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import com.lazynotes.android.feature.timeline.LocalTimelineColors
import com.lazynotes.shared.timeline.Confirmation
import com.lazynotes.shared.timeline.ConfirmationKind

/** 丢弃输入与永久删除共用的确认框。 */
@Composable
internal fun TimelineConfirmationDialog(
    confirmation: Confirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val isDelete = confirmation.kind == ConfirmationKind.Delete
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.ink,
        textContentColor = colors.ink,
        title = { Text(if (isDelete) "删除笔记" else "提示", fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                if (isDelete) "删除后无法恢复，确定要删除这条笔记吗？"
                else "当前输入的内容将丢失，是否继续编辑？",
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = if (isDelete) "删除" else "继续编辑",
                    color = if (isDelete) colors.danger else colors.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        },
    )
}

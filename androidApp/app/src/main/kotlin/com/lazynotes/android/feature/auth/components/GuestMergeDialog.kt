package com.lazynotes.android.feature.auth.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.component.AppDialogCard
import com.lazynotes.android.ui.component.AppDialogPreviewHost
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.account.AuthPreviewFixtures
import com.lazynotes.shared.account.GuestMergeDialogState

/**
 * 游客笔记合并确认纯 UI 卡片：脱离 Dialog 窗口宿主以便独立预览。
 * 明示目标账号邮箱与待迁入数量，覆盖变更复核与失败重试状态。
 */
@Composable
internal fun GuestMergeDialogCard(
    dialog: GuestMergeDialogState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    AppDialogCard(
        title = "合并游客笔记？",
        confirmText = when {
            dialog.merging -> "合并中…"
            dialog.failed -> "重试合并"
            dialog.reviewRequired -> "确认合并"
            else -> "合并"
        },
        dismissText = "暂不合并",
        canDismiss = dialog.canDismiss,
        canConfirm = !dialog.merging,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "将本机的 ${dialog.noteCount} 条游客笔记合并到 ${dialog.email}？选择「暂不合并」后数据仍保留在本机游客空间，退出账号后可继续查看。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            if (dialog.reviewRequired) {
                Text(
                    text = "本机游客笔记数量或内容已变化，请按最新 ${dialog.noteCount} 条重新确认。",
                    color = colors.link,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
            if (dialog.failed) {
                Text(
                    text = "合并写入失败，请重试。游客笔记仍保留在本机。",
                    color = colors.danger,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Preview(name = "游客合并确认 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "游客合并确认 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GuestMergeConfirmPreview() {
    AppDialogPreviewHost {
        GuestMergeDialogCard(
            dialog = AuthPreviewFixtures.guestMergeConfirm(),
            onDismiss = {},
            onConfirm = {},
        )
    }
}

@Preview(name = "游客合并复核 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "游客合并复核 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GuestMergeReviewRequiredPreview() {
    AppDialogPreviewHost {
        GuestMergeDialogCard(
            dialog = AuthPreviewFixtures.guestMergeReviewRequired(),
            onDismiss = {},
            onConfirm = {},
        )
    }
}

@Preview(name = "游客合并失败 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "游客合并失败 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GuestMergeFailedPreview() {
    AppDialogPreviewHost {
        GuestMergeDialogCard(
            dialog = AuthPreviewFixtures.guestMergeFailed(),
            onDismiss = {},
            onConfirm = {},
        )
    }
}

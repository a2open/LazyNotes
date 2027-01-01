package com.lazynotes.android.ui.component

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

/**
 * 弹窗宿主负责处理返回键和遮罩点击。
 *
 * @param canDismiss 是否允许通过返回键或点击遮罩关闭。
 */
@Composable
internal fun AppDialogHost(
    canDismiss: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss,
        ),
        content = content,
    )
}

/**
 * 通用弹窗卡片，可脱离窗口宿主独立预览。
 *
 * @param dismissText 为 null 时隐藏取消按钮。
 * @param confirmColor 确认按钮可用时的文字颜色，禁用时使用弱化色。
 */
@Composable
internal fun AppDialogCard(
    title: String,
    confirmText: String,
    canDismiss: Boolean,
    canConfirm: Boolean,
    dismissText: String? = "取消",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmColor: Color = LocalTimelineColors.current.primary,
    content: @Composable () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Surface(
        modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp),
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
                text = title,
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            content()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dismissText != null) {
                    TextButton(onClick = onDismiss, enabled = canDismiss) {
                        Text(dismissText, color = colors.muted)
                    }
                }
                TextButton(onClick = onConfirm, enabled = canConfirm) {
                    Text(
                        text = confirmText,
                        color = if (canConfirm) confirmColor else colors.muted,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

/** 仅在预览中为弹窗卡片模拟半透明遮罩。 */
@Composable
internal fun AppDialogPreviewHost(content: @Composable () -> Unit) {
    LazyNotesTheme {
        Box(
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.38f))
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

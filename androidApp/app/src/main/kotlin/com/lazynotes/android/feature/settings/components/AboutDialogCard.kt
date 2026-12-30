package com.lazynotes.android.feature.settings.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.BuildConfig
import com.lazynotes.android.ui.component.AppDialogCard
import com.lazynotes.android.ui.component.AppDialogPreviewHost
import com.lazynotes.android.ui.theme.LocalTimelineColors

/** 「关于懒人笔记」纯 UI 卡片，脱离 Dialog 窗口便于独立预览。 */
@Composable
internal fun AboutDialogCard(
    versionName: String = BuildConfig.VERSION_NAME,
    onDismiss: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    AppDialogCard(
        title = "懒人笔记",
        confirmText = "知道了",
        canDismiss = true,
        canConfirm = true,
        dismissText = null,
        onDismiss = onDismiss,
        onConfirm = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "版本 $versionName",
                color = colors.muted,
                fontSize = 13.sp,
            )
            Text(
                text = "像给自己发消息一样，随手记下灵感与生活，离线可用，之后再慢慢整理。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}

@Preview(name = "关于弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "关于弹窗 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun AboutDialogPreview() {
    AppDialogPreviewHost {
        AboutDialogCard(versionName = "0.2.0", onDismiss = {})
    }
}

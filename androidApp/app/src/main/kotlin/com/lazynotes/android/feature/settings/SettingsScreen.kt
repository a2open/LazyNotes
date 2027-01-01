package com.lazynotes.android.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.BuildConfig
import com.lazynotes.android.feature.profile.components.SignOutDialogCard
import com.lazynotes.android.feature.settings.components.AboutDialogCard
import com.lazynotes.android.ui.component.ActionRow
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.SignOutDialogState

/** 设置页事件。 */
internal class SettingsActions(
    val onBack: () -> Unit = {},
    val onOpenAccountSecurity: () -> Unit = {},
    val onOpenAbout: () -> Unit = {},
    /** 仅在已登录且提供回调时显示退出入口。 */
    val onRequestSignOut: (() -> Unit)? = null,
    val onDismissSignOutDialog: () -> Unit = {},
    /** 确认退出或重试清理本机凭据。 */
    val onConfirmSignOut: () -> Unit = {},
)

/**
 * 游客态隐藏「账号与安全」及「退出登录」，始终保留「关于懒人笔记」。
 *
 * @param signOutDialog 为 null 时隐藏退出确认弹窗。
 */
@Composable
internal fun SettingsScreen(
    signedIn: Boolean,
    signOutDialog: SignOutDialogState? = null,
    actions: SettingsActions = SettingsActions(),
    versionName: String = BuildConfig.VERSION_NAME,
    showAboutDialog: Boolean = false,
    onDismissAboutDialog: () -> Unit = {},
) {
    val colors = LocalTimelineColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "设置", onBack = actions.onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                if (signedIn) {
                    Spacer(Modifier.height(12.dp))
                    ActionRow(title = "账号与安全", onClick = actions.onOpenAccountSecurity)
                }
                Spacer(Modifier.height(12.dp))
                ActionRow(
                    title = "关于懒人笔记",
                    trailingText = "v$versionName",
                    onClick = actions.onOpenAbout,
                )
                if (signedIn) {
                    actions.onRequestSignOut?.let { onSignOut ->
                        Spacer(Modifier.height(12.dp))
                        CenteredSettingsActionRow(title = "退出登录", onClick = onSignOut)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showAboutDialog) {
        AppDialogHost(canDismiss = true, onDismiss = onDismissAboutDialog) {
            AboutDialogCard(versionName = versionName, onDismiss = onDismissAboutDialog)
        }
    }

    signOutDialog?.let { dialog ->
        AppDialogHost(canDismiss = dialog.canDismiss, onDismiss = actions.onDismissSignOutDialog) {
            SignOutDialogCard(
                dialog = dialog,
                onDismiss = actions.onDismissSignOutDialog,
                onConfirm = actions.onConfirmSignOut,
            )
        }
    }
}

@Composable
private fun CenteredSettingsActionRow(
    title: String,
    onClick: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            color = colors.ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Preview(name = "设置 · 已登录浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsSignedInLightPreview() {
    LazyNotesTheme(darkTheme = false) {
        SettingsScreen(
            signedIn = true,
            actions = SettingsActions(onRequestSignOut = {}),
            versionName = "0.2.0",
        )
    }
}

@Preview(
    name = "设置 · 已登录深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SettingsSignedInDarkPreview() {
    LazyNotesTheme(darkTheme = true) {
        SettingsScreen(
            signedIn = true,
            actions = SettingsActions(onRequestSignOut = {}),
            versionName = "0.2.0",
        )
    }
}

@Preview(name = "设置 · 游客浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsGuestLightPreview() {
    LazyNotesTheme(darkTheme = false) {
        SettingsScreen(signedIn = false, versionName = "0.2.0")
    }
}

@Preview(
    name = "设置 · 游客深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SettingsGuestDarkPreview() {
    LazyNotesTheme(darkTheme = true) {
        SettingsScreen(signedIn = false, versionName = "0.2.0")
    }
}

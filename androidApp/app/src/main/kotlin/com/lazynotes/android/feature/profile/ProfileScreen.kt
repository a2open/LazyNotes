package com.lazynotes.android.feature.profile

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.profile.components.AboutDialogCard
import com.lazynotes.android.feature.profile.components.DeleteAccountDialogCard
import com.lazynotes.android.feature.profile.components.NicknameEditorDialogCard
import com.lazynotes.android.feature.profile.components.ProfileHeaderCard
import com.lazynotes.android.feature.profile.components.SignOutDialogCard
import com.lazynotes.android.ui.component.ActionRow
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.ProfileError
import com.lazynotes.shared.profile.ProfilePreviewFixtures
import com.lazynotes.shared.profile.ProfileState
import com.lazynotes.shared.profile.ProfileSyncStatus

/**
 * 个人主页纯 UI 页面：不持有 ViewModel 或 Store，仅根据 [state] 渲染身份卡片、资料项、同步入口与关于入口。
 * 游客态在传入登录/注册回调时展示账号入口；未配置云端环境时保持纯本地体验。
 */
@Composable
internal fun ProfileScreen(
    state: ProfileState,
    actions: ProfileActions = ProfileActions(),
    showAboutDialog: Boolean = false,
    onDismissAboutDialog: () -> Unit = {},
) {
    val colors = LocalTimelineColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "个人主页", onBack = actions.onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                Spacer(Modifier.height(12.dp))
                ProfileHeaderCard(
                    identity = state.identity,
                    stats = state.stats,
                    onRetryStats = actions.onRetryStats,
                )
                ProfileInlineError(state.error)
                if (state.deletionPostponed) {
                    actions.onRequestDeleteAccount?.let { resume ->
                        Spacer(Modifier.height(12.dp))
                        ActionRow(title = "继续清理注销账号", onClick = resume)
                    }
                } else if (state.identity.signedIn) {
                    SignedInSections(state = state, actions = actions)
                } else {
                    GuestAuthSections(actions = actions)
                }
                Spacer(Modifier.height(12.dp))
                ActionRow(title = "关于懒人笔记", onClick = actions.onOpenAbout)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    state.nicknameDraft?.let { draft ->
        AppDialogHost(canDismiss = !state.savingNickname, onDismiss = actions.onDismissNicknameEditor) {
            NicknameEditorDialogCard(
                draft = draft,
                saving = state.savingNickname,
                canSave = state.canSaveNickname,
                error = state.error,
                onUpdateDraft = actions.onUpdateNicknameDraft,
                onDismiss = actions.onDismissNicknameEditor,
                onSave = actions.onSaveNickname,
            )
        }
    }

    if (showAboutDialog) {
        AppDialogHost(canDismiss = true, onDismiss = onDismissAboutDialog) {
            AboutDialogCard(onDismiss = onDismissAboutDialog)
        }
    }

    state.signOutDialog?.let { dialog ->
        AppDialogHost(canDismiss = dialog.canDismiss, onDismiss = actions.onDismissSignOutDialog) {
            SignOutDialogCard(
                dialog = dialog,
                onDismiss = actions.onDismissSignOutDialog,
                onConfirm = actions.onConfirmSignOut,
            )
        }
    }

    state.deleteAccountDialog?.let { dialog ->
        AppDialogHost(canDismiss = dialog.canDismiss, onDismiss = actions.onDismissDeleteAccountDialog) {
            DeleteAccountDialogCard(
                dialog = dialog,
                onSendCode = actions.onSendDeleteCode,
                onUpdateCode = actions.onUpdateDeleteCode,
                onDismiss = actions.onDismissDeleteAccountDialog,
                onConfirm = actions.onConfirmDeleteAccount,
            )
        }
    }
}

@Composable
private fun ProfileInlineError(error: ProfileError?) {
    val message = when (error) {
        ProfileError.AvatarUploadFailed -> "头像更新失败，已保留原头像"
        ProfileError.SyncUnavailable -> "当前不可同步，请检查网络或重新登录"
        else -> null
    } ?: return
    Text(
        text = message,
        color = LocalTimelineColors.current.danger,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 17.dp, vertical = 8.dp),
    )
}

@Composable
private fun GuestAuthSections(actions: ProfileActions) {
    val onLogin = actions.onOpenLogin
    val onRegister = actions.onOpenRegister
    if (onLogin == null && onRegister == null) return
    Spacer(Modifier.height(12.dp))
    Column(modifier = Modifier.fillMaxWidth().background(LocalTimelineColors.current.surface)) {
        if (onLogin != null) {
            ActionRow(title = "登录", onClick = onLogin)
        }
        if (onLogin != null && onRegister != null) SectionDivider()
        if (onRegister != null) {
            ActionRow(title = "注册新账号", onClick = onRegister)
        }
    }
}

@Composable
private fun SignedInSections(
    state: ProfileState,
    actions: ProfileActions,
) {
    val colors = LocalTimelineColors.current
    Spacer(Modifier.height(12.dp))
    Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        ActionRow(
            title = "头像",
            trailingText = if (state.uploadingAvatar) "更新中…" else "更换",
            enabled = state.canEditProfile,
            onClick = actions.onPickAvatar,
        )
        SectionDivider()
        ActionRow(
            title = "昵称",
            trailingText = state.identity.nicknameSummary,
            enabled = state.canEditProfile,
            onClick = actions.onOpenNicknameEditor,
        )
    }

    if (state.syncStatus == ProfileSyncStatus.ReauthenticationRequired) {
        actions.onOpenLogin?.let { relogin ->
            Spacer(Modifier.height(12.dp))
            ActionRow(title = "重新登录", trailingText = "会话已失效", onClick = relogin)
        }
    }

    actions.onRequestManualSync?.let { onSync ->
        Spacer(Modifier.height(12.dp))
        ActionRow(
            title = if (state.syncStatus == ProfileSyncStatus.Failed) "重试同步" else "手动同步",
            trailingText = syncStatusLabel(state.syncStatus),
            enabled = state.syncStatus != ProfileSyncStatus.Syncing,
            onClick = onSync,
        )
    }

    val hasAccountActions = actions.onOpenChangePassword != null ||
        actions.onRequestSignOut != null ||
        actions.onRequestDeleteAccount != null
    if (hasAccountActions) {
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
            var printed = false
            actions.onOpenChangePassword?.let { onChangePassword ->
                ActionRow(title = "修改密码", onClick = onChangePassword)
                printed = true
            }
            actions.onRequestSignOut?.let { onSignOut ->
                if (printed) SectionDivider()
                ActionRow(title = "退出登录", showChevron = false, onClick = onSignOut)
                printed = true
            }
            actions.onRequestDeleteAccount?.let { onDeleteAccount ->
                if (printed) SectionDivider()
                ActionRow(
                    title = "注销账号",
                    showChevron = false,
                    destructive = true,
                    onClick = onDeleteAccount,
                )
            }
        }
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 17.dp),
        color = LocalTimelineColors.current.divider,
        thickness = 0.5.dp,
    )
}

private fun syncStatusLabel(status: ProfileSyncStatus): String = when (status) {
    ProfileSyncStatus.Idle -> "已同步"
    ProfileSyncStatus.Syncing -> "同步中…"
    ProfileSyncStatus.Offline -> "离线"
    ProfileSyncStatus.Failed -> "同步失败"
    ProfileSyncStatus.ReauthenticationRequired -> "请重新登录"
}

@Composable
private fun ProfilePreviewHost(
    state: ProfileState,
    darkTheme: Boolean,
    showAccountActions: Boolean = state.identity.signedIn || state.deletionPostponed,
) {
    LazyNotesTheme(darkTheme = darkTheme) {
        ProfileScreen(
            state = state,
            actions = if (showAccountActions) {
                ProfileActions(
                    onOpenLogin = {},
                    onRequestManualSync = {},
                    onOpenChangePassword = {},
                    onRequestSignOut = {},
                    onRequestDeleteAccount = {},
                )
            } else {
                ProfileActions(
                    onOpenLogin = {},
                    onOpenRegister = {},
                )
            },
        )
    }
}

@Preview(name = "个人主页 · 游客浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileGuestLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.guest(), darkTheme = false)

@Preview(name = "个人主页 · 游客深色", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProfileGuestDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.guest(), darkTheme = true)

@Preview(name = "个人主页 · 已登录未设昵称浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileSignedInDefaultLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.signedInDefaultNickname(), darkTheme = false)

@Preview(name = "个人主页 · 已登录小满浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileSignedInNamedLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.signedInNamed(), darkTheme = false)

@Preview(name = "个人主页 · 已登录小满深色", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProfileSignedInNamedDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.signedInNamed(), darkTheme = true)

@Preview(name = "个人主页 · 同步与头像失败浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileFailureLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.syncFailedWithAvatarError(), darkTheme = false)

@Preview(name = "个人主页 · 同步与头像失败深色", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProfileFailureDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.syncFailedWithAvatarError(), darkTheme = true)

@Preview(name = "个人主页 · 稍后清理", showBackground = true, widthDp = 390, heightDp = 370)
@Composable
private fun ProfileCleanupPostponedPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.deletionPostponed(), darkTheme = false)

@Preview(name = "个人主页 · 会话失效浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileReauthRequiredLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.reauthenticationRequired(), darkTheme = false)

@Preview(name = "个人主页 · 会话失效深色", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProfileReauthRequiredDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.reauthenticationRequired(), darkTheme = true)

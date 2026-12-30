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
import com.lazynotes.android.feature.profile.components.DeleteAccountDialogCard
import com.lazynotes.android.feature.profile.components.ProfileHeaderCard
import com.lazynotes.android.ui.component.ActionRow
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.icon.SearchIcon
import com.lazynotes.android.ui.icon.TagIcon
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.DeleteAccountDialogState
import com.lazynotes.shared.profile.ProfileError
import com.lazynotes.shared.profile.ProfilePreviewFixtures
import com.lazynotes.shared.profile.ProfileState
import com.lazynotes.shared.profile.ProfileSyncStatus

/**
 * 个人主页纯 UI 页面：不持有 ViewModel 或 Store，仅根据 [state] 渲染身份顶卡、空间统计、
 * 同步状态、游客登录/注册入口、注销续跑提醒与设置入口。
 *
 * @param state 个人主页不可变状态快照。
 * @param actions 页面导航与业务事件回调集合。
 * @param deleteAccountDialog 本页展示的注销清理续跑弹层；路由层仅在从本页唤起续跑时传入，避免与账号安全页重叠弹窗。
 */
@Composable
internal fun ProfileScreen(
    state: ProfileState,
    actions: ProfileActions = ProfileActions(),
    deleteAccountDialog: DeleteAccountDialogState? = state.deleteAccountDialog,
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
                    onOpenProfileInfo = if (state.identity.signedIn) actions.onOpenProfileInfo else null,
                )
                ProfileSyncInlineError(state.error)
                if (state.deletionPostponed) {
                    actions.onRequestDeleteAccount?.let { resume ->
                        Spacer(Modifier.height(12.dp))
                        ActionRow(title = "继续清理注销账号", onClick = resume)
                    }
                } else if (state.identity.signedIn) {
                    SignedInSyncSections(state = state, actions = actions)
                } else {
                    actions.onOpenAuth?.let { onAuth ->
                        Spacer(Modifier.height(12.dp))
                        ActionRow(title = "登录/注册", onClick = onAuth)
                    }
                }
                Spacer(Modifier.height(12.dp))
                ProfileContentEntriesSection(
                    onOpenSearch = actions.onOpenSearch,
                    onOpenTagManagement = actions.onOpenTagManagement,
                )
                Spacer(Modifier.height(12.dp))
                ActionRow(title = "设置", onClick = actions.onOpenSettings)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    deleteAccountDialog?.let { dialog ->
        AppDialogHost(
            canDismiss = dialog.canDismiss,
            onDismiss = actions.onDismissDeleteAccountDialog
        ) {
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
private fun ProfileContentEntriesSection(
    onOpenSearch: () -> Unit,
    onOpenTagManagement: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        ActionRow(
            title = "查看聊天记录",
            leadingIcon = { SearchIcon(color = colors.ink) },
            onClick = onOpenSearch,
        )
        HorizontalDivider(
            modifier = Modifier.padding(start = 53.dp),
            color = colors.divider,
            thickness = 0.5.dp,
        )
        ActionRow(
            title = "标签管理",
            leadingIcon = { TagIcon(color = colors.ink) },
            onClick = onOpenTagManagement,
        )
    }
}

@Composable
private fun ProfileSyncInlineError(error: ProfileError?) {
    if (error != ProfileError.SyncUnavailable) return
    Text(
        text = "当前不可同步，请检查网络或重新登录",
        color = LocalTimelineColors.current.danger,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 17.dp, vertical = 8.dp),
    )
}

@Composable
private fun SignedInSyncSections(
    state: ProfileState,
    actions: ProfileActions,
) {
    if (state.syncStatus == ProfileSyncStatus.ReauthenticationRequired) {
        actions.onOpenAuth?.let { relogin ->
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
}

private fun syncStatusLabel(status: ProfileSyncStatus): String = when (status) {
    ProfileSyncStatus.Idle -> "已同步"
    ProfileSyncStatus.Syncing -> "同步中…"
    ProfileSyncStatus.Offline -> "离线"
    ProfileSyncStatus.Failed -> "同步失败"
    ProfileSyncStatus.ContentRejected -> "请检查标签或正文"
    ProfileSyncStatus.Conflict -> "同步异常，操作冲突"
    ProfileSyncStatus.ReauthenticationRequired -> "请重新登录"
}

@Composable
private fun ProfilePreviewHost(
    state: ProfileState,
    darkTheme: Boolean,
) {
    LazyNotesTheme(darkTheme = darkTheme) {
        ProfileScreen(
            state = state,
            actions = if (state.identity.signedIn || state.deletionPostponed) {
                ProfileActions(
                    onOpenProfileInfo = {},
                    onOpenAuth = {},
                    onRequestManualSync = {},
                    onRequestDeleteAccount = {},
                )
            } else {
                ProfileActions(onOpenAuth = {})
            },
        )
    }
}

@Preview(name = "个人主页 · 游客浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileGuestLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.guest(), darkTheme = false)

@Preview(
    name = "个人主页 · 游客深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ProfileGuestDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.guest(), darkTheme = true)

@Preview(
    name = "个人主页 · 已登录未设昵称浅色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844
)
@Composable
private fun ProfileSignedInDefaultLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.signedInDefaultNickname(), darkTheme = false)

@Preview(name = "个人主页 · 已登录小满浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileSignedInNamedLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.signedInNamed(), darkTheme = false)

@Preview(
    name = "个人主页 · 已登录小满深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ProfileSignedInNamedDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.signedInNamed(), darkTheme = true)

@Preview(name = "个人主页 · 同步失败浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileSyncFailedLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.syncFailedWithAvatarError(), darkTheme = false)

@Preview(
    name = "个人主页 · 同步失败深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ProfileSyncFailedDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.syncFailedWithAvatarError(), darkTheme = true)

@Preview(name = "个人主页 · 稍后清理", showBackground = true, widthDp = 390, heightDp = 370)
@Composable
private fun ProfileCleanupPostponedPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.deletionPostponed(), darkTheme = false)

@Preview(name = "个人主页 · 会话失效浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileReauthRequiredLightPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.reauthenticationRequired(), darkTheme = false)

@Preview(
    name = "个人主页 · 会话失效深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ProfileReauthRequiredDarkPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.reauthenticationRequired(), darkTheme = true)

@Preview(name = "个人主页 · 内容被拒", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileContentRejectedPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.syncRejected(conflict = false), darkTheme = false)

@Preview(
    name = "个人主页 · 操作冲突",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ProfileConflictPreview() =
    ProfilePreviewHost(ProfilePreviewFixtures.syncRejected(conflict = true), darkTheme = true)

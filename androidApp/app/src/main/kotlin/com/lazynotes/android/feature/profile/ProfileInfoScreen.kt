package com.lazynotes.android.feature.profile

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.profile.components.NicknameEditorDialogCard
import com.lazynotes.android.ui.component.ActionRow
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.component.UserAvatar
import com.lazynotes.android.ui.icon.ChevronRightIcon
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.ProfileError
import com.lazynotes.shared.profile.ProfilePreviewFixtures
import com.lazynotes.shared.profile.ProfileState
import com.lazynotes.shared.profile.ProfileSyncStatus

/** 个人信息页纯展示回调集合，由路由绑定至 ViewModel，预览使用默认空实现。 */
internal class ProfileInfoActions(
    /** 返回个人主页。 */
    val onBack: () -> Unit = {},
    /** 点击头像行拉起系统选图。 */
    val onPickAvatar: () -> Unit = {},
    /** 点击昵称行打开昵称编辑弹窗。 */
    val onOpenNicknameEditor: () -> Unit = {},
    /** 更新昵称输入框内容。 */
    val onUpdateNicknameDraft: (String) -> Unit = {},
    /** 关闭昵称编辑弹窗，不保存改动。 */
    val onDismissNicknameEditor: () -> Unit = {},
    /** 保存昵称修改；留空时恢复默认标题与称呼。 */
    val onSaveNickname: () -> Unit = {},
)

/**
 * 个人信息纯 UI 页面：集中管理已登录账号的头像、昵称与只读邮箱展示。
 * 离线或会话失效时页面仍可读，编辑行禁用并给出原因说明。
 */
@Composable
internal fun ProfileInfoScreen(
    state: ProfileState,
    actions: ProfileInfoActions = ProfileInfoActions(),
) {
    val colors = LocalTimelineColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "个人信息", onBack = actions.onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                Spacer(Modifier.height(12.dp))
                Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
                    ProfileAvatarRow(
                        avatarPath = state.identity.avatarPath,
                        uploading = state.uploadingAvatar,
                        enabled = state.canEditProfile,
                        onClick = actions.onPickAvatar,
                    )
                    ProfileInfoDivider()
                    ActionRow(
                        title = "昵称",
                        trailingText = state.identity.nicknameSummary,
                        enabled = state.canEditProfile,
                        onClick = actions.onOpenNicknameEditor,
                    )
                    ProfileInfoDivider()
                    ProfileReadOnlyRow(
                        title = "邮箱",
                        value = state.identity.email.orEmpty(),
                    )
                }
                ProfileInfoFeedback(state)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    state.nicknameDraft?.let { draft ->
        AppDialogHost(
            canDismiss = !state.savingNickname,
            onDismiss = actions.onDismissNicknameEditor
        ) {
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
}

@Composable
private fun ProfileAvatarRow(
    avatarPath: String?,
    uploading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 17.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "头像",
            color = colors.ink,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
        )
        if (uploading) {
            Text(text = "更新中…", color = colors.muted, fontSize = 14.sp)
            Spacer(Modifier.width(10.dp))
        }
        UserAvatar(
            avatarPath = avatarPath,
            size = 44.dp,
            cornerRadius = 6.dp,
            contentDescription = "用户头像",
        )
        Spacer(Modifier.width(8.dp))
        ChevronRightIcon(color = colors.muted)
    }
}

@Composable
private fun ProfileReadOnlyRow(
    title: String,
    value: String,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, color = colors.ink, fontSize = 16.sp)
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            color = colors.muted,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
private fun ProfileInfoFeedback(state: ProfileState) {
    val colors = LocalTimelineColors.current
    val (message, color) = when {
        state.error == ProfileError.AvatarUploadFailed ->
            "头像更新失败，已保留原头像" to colors.danger

        !state.canEditProfile && !state.uploadingAvatar && !state.savingNickname -> {
            val reason = if (state.syncStatus == ProfileSyncStatus.ReauthenticationRequired) {
                "会话已失效，请重新登录后修改资料"
            } else {
                "当前离线，恢复网络后可修改资料"
            }
            reason to colors.muted
        }

        else -> return
    }
    Text(
        text = message,
        color = color,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 17.dp, vertical = 10.dp),
    )
}

@Composable
private fun ProfileInfoDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 17.dp),
        color = LocalTimelineColors.current.divider,
        thickness = 0.5.dp,
    )
}

@Preview(name = "个人信息 · 已设昵称浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileInfoNamedLightPreview() {
    LazyNotesTheme(darkTheme = false) {
        ProfileInfoScreen(state = ProfilePreviewFixtures.signedInNamed())
    }
}

@Preview(
    name = "个人信息 · 已设昵称深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ProfileInfoNamedDarkPreview() {
    LazyNotesTheme(darkTheme = true) {
        ProfileInfoScreen(state = ProfilePreviewFixtures.signedInNamed())
    }
}

@Preview(name = "个人信息 · 未设昵称浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileInfoDefaultNicknameLightPreview() {
    LazyNotesTheme(darkTheme = false) {
        ProfileInfoScreen(state = ProfilePreviewFixtures.signedInDefaultNickname())
    }
}

@Preview(name = "个人信息 · 头像失败浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileInfoAvatarFailedLightPreview() {
    LazyNotesTheme(darkTheme = false) {
        ProfileInfoScreen(state = ProfilePreviewFixtures.syncFailedWithAvatarError())
    }
}

@Preview(name = "个人信息 · 离线只读浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ProfileInfoOfflineLightPreview() {
    LazyNotesTheme(darkTheme = false) {
        ProfileInfoScreen(state = ProfilePreviewFixtures.offlineSignedIn())
    }
}

@Preview(
    name = "个人信息 · 离线只读深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ProfileInfoOfflineDarkPreview() {
    LazyNotesTheme(darkTheme = true) {
        ProfileInfoScreen(state = ProfilePreviewFixtures.offlineSignedIn())
    }
}

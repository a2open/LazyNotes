package com.lazynotes.android.feature.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * 个人主页路由容器：负责绑定 [ProfileViewModel]、系统选图与「关于」弹窗局部状态。
 * 仅在已配置云端环境时注入登录与注册入口。
 */
@Composable
internal fun ProfileRoute(
    onBack: () -> Unit,
    onOpenAuth: (Boolean) -> Unit = {},
    viewModel: ProfileViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    val authConfigured = viewModel.isAuthConfigured

    val avatarPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.replaceAvatarFromUri(uri)
        }
    }

    val actions = remember(viewModel, onBack, onOpenAuth, authConfigured, avatarPicker) {
        ProfileActions(
            onBack = onBack,
            onPickAvatar = {
                avatarPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            },
            onOpenNicknameEditor = viewModel::openNicknameEditor,
            onUpdateNicknameDraft = viewModel::updateNicknameDraft,
            onDismissNicknameEditor = viewModel::dismissNicknameEditor,
            onSaveNickname = viewModel::saveNickname,
            onRequestManualSync = viewModel::requestManualSync,
            onRetryStats = viewModel::retryStats,
            onDismissError = viewModel::dismissError,
            onOpenAbout = { showAboutDialog = true },
            onOpenLogin = if (authConfigured) ({ onOpenAuth(false) }) else null,
            onOpenRegister = if (authConfigured) ({ onOpenAuth(true) }) else null,
            onRequestSignOut = viewModel::requestSignOut,
            onDismissSignOutDialog = viewModel::dismissSignOutDialog,
            onConfirmSignOut = viewModel::confirmSignOut,
            onRequestDeleteAccount = viewModel::requestDeleteAccount,
            onDismissDeleteAccountDialog = viewModel::dismissDeleteAccountDialog,
            onSendDeleteCode = viewModel::sendDeleteCode,
            onUpdateDeleteCode = viewModel::updateDeleteCode,
            onConfirmDeleteAccount = viewModel::confirmDeleteAccount,
        )
    }

    ProfileScreen(
        state = state,
        actions = actions,
        showAboutDialog = showAboutDialog,
        onDismissAboutDialog = { showAboutDialog = false },
    )
}

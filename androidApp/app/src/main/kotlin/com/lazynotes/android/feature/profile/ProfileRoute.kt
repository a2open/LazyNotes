package com.lazynotes.android.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lazynotes.android.core.state.appViewModel

/**
 * 个人主页路由容器：绑定 [ProfileViewModel] 与二级导航（个人信息、登录/注册、设置）。
 * 仅在从本页点击「继续清理注销账号」时由本页承接注销弹层，避免与账号安全页产生双弹窗。
 *
 * @param onOpenAuth 打开登录/注册页回调，参数表示是否默认进入注册模式。
 */
@Composable
internal fun ProfileRoute(
    onBack: () -> Unit,
    onOpenProfileInfo: () -> Unit = {},
    onOpenAuth: (Boolean) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenTagManagement: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    viewModel: ProfileViewModel = appViewModel { ProfileViewModel(it) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val authConfigured = viewModel.isAuthConfigured
    var presentingDeleteResume by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.deleteAccountDialog) {
        if (state.deleteAccountDialog == null) {
            presentingDeleteResume = false
        }
    }

    val actions = remember(
        viewModel,
        onBack,
        onOpenProfileInfo,
        onOpenAuth,
        onOpenSearch,
        onOpenTagManagement,
        onOpenSettings,
        authConfigured,
    ) {
        ProfileActions(
            onBack = onBack,
            onOpenProfileInfo = onOpenProfileInfo,
            onOpenAuth = if (authConfigured) ({ onOpenAuth(false) }) else null,
            onRequestManualSync = viewModel::requestManualSync,
            onRetryStats = viewModel::retryStats,
            onOpenSearch = onOpenSearch,
            onOpenTagManagement = onOpenTagManagement,
            onOpenSettings = onOpenSettings,
            onRequestDeleteAccount = {
                presentingDeleteResume = true
                viewModel.requestDeleteAccount()
            },
            onDismissDeleteAccountDialog = {
                presentingDeleteResume = false
                viewModel.dismissDeleteAccountDialog()
            },
            onSendDeleteCode = viewModel::sendDeleteCode,
            onUpdateDeleteCode = viewModel::updateDeleteCode,
            onConfirmDeleteAccount = viewModel::confirmDeleteAccount,
        )
    }

    ProfileScreen(
        state = state,
        actions = actions,
        deleteAccountDialog = state.deleteAccountDialog.takeIf { presentingDeleteResume },
    )
}

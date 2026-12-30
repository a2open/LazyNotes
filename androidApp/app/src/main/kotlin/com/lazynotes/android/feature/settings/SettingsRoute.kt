package com.lazynotes.android.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lazynotes.android.feature.profile.ProfileViewModel

/**
 * 设置页路由容器：绑定 [ProfileViewModel]（关闭空间统计订阅）与「关于」弹窗局部状态。
 */
@Composable
internal fun SettingsRoute(
    onBack: () -> Unit,
    onOpenAccountSecurity: () -> Unit = {},
    viewModel: ProfileViewModel = viewModel(
        factory = remember {
            ProfileViewModel.factory(
                observeStats = false,
                observeExitDialogs = true
            )
        },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }

    val actions = remember(viewModel, onBack, onOpenAccountSecurity) {
        SettingsActions(
            onBack = onBack,
            onOpenAccountSecurity = onOpenAccountSecurity,
            onOpenAbout = { showAboutDialog = true },
            onRequestSignOut = viewModel::requestSignOut,
            onDismissSignOutDialog = viewModel::dismissSignOutDialog,
            onConfirmSignOut = viewModel::confirmSignOut,
        )
    }

    SettingsScreen(
        signedIn = state.identity.signedIn,
        signOutDialog = state.signOutDialog,
        actions = actions,
        showAboutDialog = showAboutDialog,
        onDismissAboutDialog = { showAboutDialog = false },
    )
}

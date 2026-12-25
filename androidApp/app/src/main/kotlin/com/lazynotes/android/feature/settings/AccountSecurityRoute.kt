package com.lazynotes.android.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lazynotes.android.feature.profile.ProfileViewModel

/**
 * 账号与安全路由容器：仅订阅账号邮箱与注销弹层状态，离页时通过 [ProfileViewModel.onCleared] 释放未确认弹层。
 */
@Composable
internal fun AccountSecurityRoute(
    onBack: () -> Unit,
    viewModel: ProfileViewModel = viewModel(
        factory = remember { ProfileViewModel.factory(observeStats = false, observeExitDialogs = true) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val actions = remember(viewModel, onBack) {
        AccountSecurityActions(
            onBack = onBack,
            onRequestDeleteAccount = viewModel::requestDeleteAccount,
            onDismissDeleteAccountDialog = viewModel::dismissDeleteAccountDialog,
            onSendDeleteCode = viewModel::sendDeleteCode,
            onUpdateDeleteCode = viewModel::updateDeleteCode,
            onConfirmDeleteAccount = viewModel::confirmDeleteAccount,
        )
    }

    AccountSecurityScreen(
        email = state.identity.email.orEmpty(),
        deleteAccountDialog = state.deleteAccountDialog,
        actions = actions,
    )
}

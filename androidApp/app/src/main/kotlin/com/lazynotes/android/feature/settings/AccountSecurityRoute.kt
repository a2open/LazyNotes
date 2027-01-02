package com.lazynotes.android.feature.settings

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lazynotes.android.core.state.findAccountStore
import com.lazynotes.android.feature.profile.ProfileViewModel
import com.lazynotes.shared.account.ChangePasswordStore

/**
 * 账号与安全路由容器：仅订阅账号邮箱与注销弹层状态，离页时通过 [ProfileViewModel.onCleared] 释放未确认弹层。
 */
@Composable
internal fun AccountSecurityRoute(
    onBack: () -> Unit,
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

    val account = (LocalContext.current.applicationContext as Application).findAccountStore()
    var passwordStore by remember(account) { mutableStateOf<ChangePasswordStore?>(null) }
    val actions = remember(viewModel, onBack, account) {
        AccountSecurityActions(
            onBack = onBack,
            onOpenChangePassword = account?.let { owner ->
                {
                    passwordStore = owner.createChangePassword()
                }
            },
            onRequestDeleteAccount = viewModel::requestDeleteAccount,
            onDismissDeleteAccountDialog = viewModel::dismissDeleteAccountDialog,
            onSendDeleteCode = viewModel::sendDeleteCode,
            onUpdateDeleteCode = viewModel::updateDeleteCode,
            onConfirmDeleteAccount = viewModel::confirmDeleteAccount,
        )
    }

    passwordStore?.let { store ->
        DisposableEffect(store) { onDispose { store.close() } }
        val passwordState by store.state.collectAsStateWithLifecycle()
        ChangePasswordDialog(passwordState, store::sendCode, store::submit) { passwordStore = null }
    }

    AccountSecurityScreen(
        email = state.identity.email.orEmpty(),
        deleteAccountDialog = state.deleteAccountDialog,
        actions = actions,
    )
}

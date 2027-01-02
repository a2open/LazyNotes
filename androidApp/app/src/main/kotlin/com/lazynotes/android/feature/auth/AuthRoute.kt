package com.lazynotes.android.feature.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lazynotes.android.core.state.appViewModel
import com.lazynotes.shared.account.AuthMode

/**
 * 登录与注册路由容器：绑定 [AuthViewModel] 与系统相册选图器。
 * 登录或注册成功后应用级 `sessionKey` 变化会自动重建根导航回到首页。
 *
 * @param register 初始模式是否为注册；为 false 时默认进入登录模式。
 */
@Composable
internal fun AuthRoute(
    register: Boolean,
    onBack: () -> Unit,
    viewModel: AuthViewModel = appViewModel { container ->
        AuthViewModel(
            container = container,
            initialMode = if (register) AuthMode.Register else AuthMode.Login,
        )
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val avatarPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.replaceAvatarFromUri(uri)
        }
    }

    val actions = remember(viewModel, onBack, avatarPicker) {
        AuthActions(
            onBack = onBack,
            onSwitchMode = viewModel::switchMode,
            onUpdateEmail = viewModel::updateEmail,
            onUpdatePassword = viewModel::updatePassword,
            onUpdateVerificationCode = viewModel::updateVerificationCode,
            onSendVerificationCode = viewModel::sendVerificationCode,
            onUpdateNickname = viewModel::updateNickname,
            onPickAvatar = {
                avatarPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            },
            onClearAvatar = viewModel::clearAvatar,
            onSubmit = viewModel::submit,
        )
    }

    AuthScreen(state = state, actions = actions)
}

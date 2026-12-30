package com.lazynotes.android.feature.auth

import android.content.res.Configuration
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.auth.components.AuthCredentialsSection
import com.lazynotes.android.feature.auth.components.AuthOptionalProfileSection
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.account.AuthFailureReason
import com.lazynotes.shared.account.AuthMode
import com.lazynotes.shared.account.AuthPreviewFixtures
import com.lazynotes.shared.account.AuthState

/**
 * 登录与注册纯 UI 页面：不持有 ViewModel 或 Store，仅根据 [state] 渲染凭据表单、可选资料与错误反馈。
 */
@Composable
internal fun AuthScreen(
    state: AuthState,
    actions: AuthActions = AuthActions(),
) {
    val colors = LocalTimelineColors.current
    val focusManager = LocalFocusManager.current
    val handleSubmit: () -> Unit = {
        focusManager.clearFocus()
        actions.onSubmit()
    }
    val handleSwitchMode: () -> Unit = {
        focusManager.clearFocus()
        actions.onSwitchMode()
    }
    val handlePickAvatar: () -> Unit = {
        focusManager.clearFocus()
        actions.onPickAvatar()
    }
    val handleSendCode: () -> Unit = {
        focusManager.clearFocus()
        actions.onSendVerificationCode()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        // 子控件优先消费点击，空白区轻点或纵向滚动表单时收起软键盘。
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(focusManager) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                },
        ) {
            PageTopBar(
                title = state.title,
                onBack = {
                    focusManager.clearFocus()
                    actions.onBack()
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .dismissKeyboardOnScroll()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                Spacer(Modifier.height(12.dp))
                AuthCredentialsSection(
                    mode = state.mode,
                    email = state.email,
                    password = state.password,
                    verificationCode = state.verificationCode,
                    sendCodeLabel = state.sendCodeLabel,
                    canSendCode = state.canSendCode,
                    canSubmit = state.canSubmit,
                    inputsEnabled = state.inputsEnabled,
                    error = state.error,
                    onUpdateEmail = actions.onUpdateEmail,
                    onUpdatePassword = actions.onUpdatePassword,
                    onUpdateVerificationCode = actions.onUpdateVerificationCode,
                    onSendVerificationCode = handleSendCode,
                    onSubmit = handleSubmit,
                )

                if (state.mode == AuthMode.Register) {
                    Spacer(Modifier.height(12.dp))
                    AuthOptionalProfileSection(
                        nickname = state.nickname,
                        avatarPath = state.avatarPath,
                        nicknameTooLong = state.nicknameTooLong,
                        enabled = state.inputsEnabled,
                        onPickAvatar = handlePickAvatar,
                        onClearAvatar = actions.onClearAvatar,
                        onUpdateNickname = actions.onUpdateNickname,
                    )
                }

                state.error?.let { reason ->
                    Text(
                        text = authFailureMessage(reason),
                        color = colors.danger,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = handleSubmit,
                    enabled = state.canSubmit,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.surface,
                        disabledContainerColor = colors.divider,
                        disabledContentColor = colors.muted,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(48.dp),
                ) {
                    Text(
                        text = state.submitLabel,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = handleSwitchMode,
                    enabled = !state.submitting,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = if (state.mode == AuthMode.Login) "注册新账号" else "已有账号，去登录",
                        color = if (!state.submitting) colors.link else colors.muted,
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** 仅响应用户纵向拖动收起软键盘，不消耗表单滚动距离。 */
@Composable
private fun Modifier.dismissKeyboardOnScroll(): Modifier {
    val focusManager = LocalFocusManager.current
    val connection = remember(focusManager) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) focusManager.clearFocus()
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}

private fun authFailureMessage(reason: AuthFailureReason): String = when (reason) {
    AuthFailureReason.InvalidEmail -> "请输入有效的邮箱地址"
    AuthFailureReason.InvalidCredentials -> "邮箱或密码不正确，请核对后重试"
    AuthFailureReason.EmailAlreadyRegistered -> "该邮箱已注册，请直接登录"
    AuthFailureReason.InvalidVerificationCode -> "验证码不正确或尚未获取"
    AuthFailureReason.VerificationExpired -> "验证码已过期，请重新发送"
    AuthFailureReason.WeakPassword -> "密码需 8～60 位，至少包含大写字母、小写字母、数字或符号中的两种"
    AuthFailureReason.RateLimited -> "操作过于频繁或触发安全校验，请稍后再试"
    AuthFailureReason.AccountRejected -> "该账号当前不可用，请重新验证或更换账号"
    AuthFailureReason.StorageError -> "本机安全存储不可用，请确认设备已解锁后重试"
    AuthFailureReason.ServiceUnavailable -> "网络或服务暂时不可用，请稍后重试"
}

@Preview(name = "登录 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun AuthLoginLightPreview() {
    LazyNotesTheme(darkTheme = false) { AuthScreen(AuthPreviewFixtures.loginFilled()) }
}

@Preview(
    name = "登录 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun AuthLoginDarkPreview() {
    LazyNotesTheme(darkTheme = true) { AuthScreen(AuthPreviewFixtures.loginInvalidCredentials()) }
}

@Preview(name = "注册 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun AuthRegisterLightPreview() {
    LazyNotesTheme(darkTheme = false) { AuthScreen(AuthPreviewFixtures.registerCodeSent()) }
}

@Preview(
    name = "注册昵称超限 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun AuthRegisterOverLimitDarkPreview() {
    LazyNotesTheme(darkTheme = true) { AuthScreen(AuthPreviewFixtures.registerNicknameTooLong()) }
}

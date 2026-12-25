package com.lazynotes.android.feature.auth.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.auth.AuthActions
import com.lazynotes.android.ui.component.UserAvatar
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.account.AuthFailureReason
import com.lazynotes.shared.account.AuthMode
import com.lazynotes.shared.account.AuthState
import com.lazynotes.shared.profile.NICKNAME_LIMIT

/**
 * 认证凭据表单卡片：包含邮箱输入、注册验证码行及支持明暗切换的密码输入。
 */
@Composable
internal fun AuthCredentialsSection(
    state: AuthState,
    actions: AuthActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTimelineColors.current
    var showPassword by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val emailHasError = state.error == AuthFailureReason.InvalidEmail ||
            state.error == AuthFailureReason.EmailAlreadyRegistered
        val passwordHasError = state.error == AuthFailureReason.InvalidCredentials ||
            state.error == AuthFailureReason.WeakPassword
        AuthField(
            value = state.email,
            onValueChange = actions.onUpdateEmail,
            label = "邮箱",
            placeholder = "name@example.com",
            enabled = state.inputsEnabled,
            keyboardType = KeyboardType.Email,
            isError = emailHasError,
            imeAction = ImeAction.Next,
        )

        if (state.mode == AuthMode.Register) {
            VerificationCodeRow(state = state, actions = actions)
        }

        AuthField(
            value = state.password,
            onValueChange = actions.onUpdatePassword,
            label = "密码",
            placeholder = if (state.mode == AuthMode.Register) "8～60 位密码" else "请输入密码",
            enabled = state.inputsEnabled,
            keyboardType = KeyboardType.Password,
            isError = passwordHasError,
            imeAction = if (state.mode == AuthMode.Login) ImeAction.Done else ImeAction.Next,
            onImeAction = {
                if (state.mode == AuthMode.Login && state.canSubmit) actions.onSubmit()
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingContent = {
                TextButton(onClick = { showPassword = !showPassword }) {
                    Text(
                        text = if (showPassword) "隐藏" else "显示",
                        color = colors.link,
                        fontSize = 13.sp,
                    )
                }
            },
        )

        if (state.mode == AuthMode.Register) {
            Text(
                text = "密码需 8～60 位，至少包含大写字母、小写字母、数字或符号中的两种。",
                color = colors.muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun VerificationCodeRow(
    state: AuthState,
    actions: AuthActions,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val codeHasError = state.error == AuthFailureReason.InvalidVerificationCode ||
            state.error == AuthFailureReason.VerificationExpired
        AuthField(
            value = state.verificationCode,
            onValueChange = actions.onUpdateVerificationCode,
            label = "验证码",
            placeholder = "邮箱验证码",
            enabled = state.inputsEnabled,
            keyboardType = KeyboardType.Number,
            isError = codeHasError,
            imeAction = ImeAction.Next,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = actions.onSendVerificationCode,
            enabled = state.canSendCode,
        ) {
            Text(
                text = state.sendCodeLabel,
                color = if (state.canSendCode) colors.link else colors.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * 注册可选个人资料卡片：允许跳过头像与昵称，或提前填写并在注册成功后自动发布。
 */
@Composable
internal fun AuthOptionalProfileSection(
    nickname: String,
    avatarPath: String?,
    nicknameTooLong: Boolean,
    enabled: Boolean,
    onPickAvatar: () -> Unit,
    onClearAvatar: () -> Unit,
    onUpdateNickname: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTimelineColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(
                avatarPath = avatarPath,
                size = 44.dp,
                cornerRadius = 8.dp,
                contentDescription = "待设置头像",
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "头像（可跳过）",
                color = colors.ink,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            if (avatarPath != null) {
                TextButton(onClick = onClearAvatar, enabled = enabled) {
                    Text("移除", color = colors.muted, fontSize = 13.sp)
                }
            }
            TextButton(onClick = onPickAvatar, enabled = enabled) {
                Text(
                    text = if (avatarPath != null) "更换" else "选择",
                    color = if (enabled) colors.link else colors.muted,
                    fontSize = 13.sp,
                )
            }
        }
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
        AuthField(
            value = nickname,
            onValueChange = onUpdateNickname,
            label = "昵称（可跳过）",
            placeholder = "默认显示「懒人」",
            enabled = enabled,
            keyboardType = KeyboardType.Text,
            isError = nicknameTooLong,
            imeAction = ImeAction.Done,
        )
        if (nicknameTooLong) {
            Text(
                text = "昵称最多 $NICKNAME_LIMIT 字",
                color = colors.danger,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    enabled: Boolean,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = LocalTimelineColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        isError = isError,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = colors.muted) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction() },
            onGo = { onImeAction() },
        ),
        visualTransformation = visualTransformation,
        trailingIcon = trailingContent,
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.divider,
            errorBorderColor = colors.danger,
            focusedLabelColor = colors.primary,
            unfocusedLabelColor = colors.muted,
            focusedContainerColor = colors.background,
            unfocusedContainerColor = colors.background,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

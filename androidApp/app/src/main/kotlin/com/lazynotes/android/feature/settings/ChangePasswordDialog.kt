package com.lazynotes.android.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.component.AppDialogCard
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.component.AppDialogPreviewHost
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.account.ChangePasswordState

/**
 * 修改密码弹窗宿主：独立窗口仅管理提交期间的关闭锁定，密码输入不会写入可恢复状态。
 *
 * @param onSubmit 提交修改密码回调，参数依次为当前密码、新密码、确认新密码与邮箱验证码。
 */
@Composable
internal fun ChangePasswordDialog(
    state: ChangePasswordState,
    onSendCode: () -> Unit,
    onSubmit: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppDialogHost(canDismiss = !state.busy, onDismiss = onDismiss) {
        ChangePasswordCard(state, onSendCode, onSubmit, onDismiss)
    }
}

/**
 * 修改密码纯展示卡片，脱离窗口宿主以便复用统一宽度约束与独立预览。
 *
 * @param onSubmit 点击确认修改或键盘完成键时的提交回调，参数依次为当前密码、新密码、确认新密码与邮箱验证码。
 */
@Composable
internal fun ChangePasswordCard(
    state: ChangePasswordState,
    onSendCode: () -> Unit,
    onSubmit: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val focusManager = LocalFocusManager.current
    var old by remember(state.completed) { mutableStateOf("") }
    var password by remember(state.completed) { mutableStateOf("") }
    var confirmation by remember(state.completed) { mutableStateOf("") }
    var code by remember(state.completed) { mutableStateOf("") }

    val handleSubmit = {
        focusManager.clearFocus()
        onSubmit(old, password, confirmation, code)
    }

    AppDialogCard(
        title = "修改密码",
        confirmText = when {
            state.completed -> "完成"
            state.busy -> "处理中…"
            else -> "确认修改"
        },
        dismissText = if (state.completed) null else "取消",
        canDismiss = !state.busy,
        canConfirm = state.completed || (!state.busy && state.sent && code.isNotBlank()),
        onDismiss = {
            focusManager.clearFocus()
            onDismiss()
        },
        onConfirm = {
            if (state.completed) {
                focusManager.clearFocus()
                onDismiss()
            } else {
                handleSubmit()
            }
        },
    ) {
        if (state.completed) {
            Text(
                text = state.message.ifBlank { "密码已修改" },
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PasswordField("当前密码", old, !state.busy) { old = it }
                PasswordField("新密码", password, !state.busy) { password = it }
                PasswordField("确认新密码", confirmation, !state.busy) { confirmation = it }
                VerificationCodeInputRow(
                    code = code,
                    sent = state.sent,
                    enabled = !state.busy,
                    onCodeChange = { code = it },
                    onSendCode = {
                        code = ""
                        focusManager.clearFocus()
                        onSendCode()
                    },
                    onDone = {
                        focusManager.clearFocus()
                        if (!state.busy && state.sent && code.isNotBlank()) handleSubmit()
                    },
                )
                if (state.message.isNotEmpty()) {
                    Text(
                        text = state.message,
                        color = colors.muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun VerificationCodeInputRow(
    code: String,
    sent: Boolean,
    enabled: Boolean,
    onCodeChange: (String) -> Unit,
    onSendCode: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            modifier = Modifier.weight(1f),
            value = code,
            onValueChange = onCodeChange,
            singleLine = true,
            enabled = enabled,
            label = { Text("邮箱验证码") },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            shape = RoundedCornerShape(8.dp),
            colors = dialogFieldColors(),
        )
        TextButton(onClick = onSendCode, enabled = enabled) {
            Text(
                text = if (sent) "重发" else "获取验证码",
                color = if (enabled) colors.link else colors.muted,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun PasswordField(
    title: String,
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(),
        value = value,
        onValueChange = onChange,
        label = { Text(title) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Next,
        ),
        shape = RoundedCornerShape(8.dp),
        colors = dialogFieldColors(),
    )
}

@Composable
private fun dialogFieldColors() = LocalTimelineColors.current.let { colors ->
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.ink,
        unfocusedTextColor = colors.ink,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.divider,
        focusedLabelColor = colors.primary,
        unfocusedLabelColor = colors.muted,
        focusedContainerColor = colors.background,
        unfocusedContainerColor = colors.background,
    )
}

@Preview(name = "修改密码 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "修改密码 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ChangePasswordPreview() {
    AppDialogPreviewHost {
        ChangePasswordCard(
            state = ChangePasswordState(sent = true, message = "验证码已发送至绑定邮箱"),
            onSendCode = {},
            onSubmit = { _, _, _, _ -> },
            onDismiss = {},
        )
    }
}

@Preview(name = "密码已修改 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "密码已修改 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ChangePasswordCompletedPreview() {
    AppDialogPreviewHost {
        ChangePasswordCard(
            state = ChangePasswordState(completed = true, message = "密码已修改"),
            onSendCode = {},
            onSubmit = { _, _, _, _ -> },
            onDismiss = {},
        )
    }
}

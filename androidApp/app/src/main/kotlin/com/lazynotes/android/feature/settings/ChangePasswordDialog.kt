package com.lazynotes.android.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.account.ChangePasswordState

/** 独立窗口只管理关闭行为，输入内容不会写入可恢复状态。 */
@Composable
internal fun ChangePasswordDialog(
    state: ChangePasswordState,
    onSendCode: () -> Unit,
    onSubmit: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = { if (!state.busy) onDismiss() }) {
        ChangePasswordCard(state, onSendCode, onSubmit, onDismiss)
    }
}

@Composable
private fun ChangePasswordCard(
    state: ChangePasswordState,
    onSendCode: () -> Unit,
    onSubmit: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.extraLarge) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("修改密码", style = MaterialTheme.typography.titleLarge)
            if (!state.completed) PasswordFields(state, onSendCode, onSubmit)
            if (state.message.isNotEmpty()) Text(state.message, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onDismiss, enabled = !state.busy) {
                Text(if (state.completed) "完成" else "取消")
            }
        }
    }
}

@Composable
private fun PasswordFields(
    state: ChangePasswordState,
    onSendCode: () -> Unit,
    onSubmit: (String, String, String, String) -> Unit,
) {
    var old by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    PasswordField("当前密码", old, !state.busy) { old = it }
    PasswordField("新密码", password, !state.busy) { password = it }
    PasswordField("确认新密码", confirmation, !state.busy) { confirmation = it }
    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(), value = code, onValueChange = { code = it }, singleLine = true, enabled = !state.busy,
        label = { Text("邮箱验证码") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = {
            TextButton(onClick = { code = ""; onSendCode() }, enabled = !state.busy) {
                Text(if (state.sent) "重新发送" else "获取验证码")
            }
        },
    )
    Button(
        onClick = { onSubmit(old, password, confirmation, code) },
        enabled = !state.busy && state.sent && code.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (state.busy) "处理中…" else "确认修改") }
}

@Composable
private fun PasswordField(title: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(), value = value, onValueChange = onChange, label = { Text(title) }, singleLine = true,
        enabled = enabled, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

@Preview(name = "修改密码 · 浅色", showBackground = true)
@Preview(name = "修改密码 · 深色", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ChangePasswordPreview() {
    LazyNotesTheme {
        ChangePasswordCard(ChangePasswordState(sent = true, message = "验证码已发送至绑定邮箱"), {}, { _, _, _, _ -> }, {})
    }
}

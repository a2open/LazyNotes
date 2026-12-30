package com.lazynotes.android.feature.profile.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.component.AppDialogCard
import com.lazynotes.android.ui.component.AppDialogPreviewHost
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.DeleteAccountDialogState
import com.lazynotes.shared.profile.DeleteAccountError
import com.lazynotes.shared.profile.DeleteAccountStep
import com.lazynotes.shared.profile.ProfilePreviewFixtures
import com.lazynotes.shared.profile.SignOutDialogState

/** 退出登录二次确认纯 UI 卡片：明示保留云端与本机未同步数据，支持安全存储异常重试。 */
@Composable
internal fun SignOutDialogCard(
    dialog: SignOutDialogState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    AppDialogCard(
        title = "退出登录",
        confirmText = when {
            dialog.signingOut -> "退出中…"
            dialog.failed -> "重试退出"
            else -> "退出"
        },
        canDismiss = dialog.canDismiss,
        canConfirm = !dialog.signingOut,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "退出后将返回游客模式，不会删除云端账号与数据。本机未同步的笔记会保留在当前账号空间，重新登录后可继续同步。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            if (dialog.failed) {
                Text(
                    text = "本机凭据清理失败，请确认设备已解锁后重试。",
                    color = colors.danger,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/** 注销账号二次确认与邮箱复核纯 UI 卡片，覆盖影响说明、验证码输入与清理中断重试。 */
@Composable
internal fun DeleteAccountDialogCard(
    dialog: DeleteAccountDialogState,
    onSendCode: () -> Unit,
    onUpdateCode: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val confirmText = when {
        dialog.busy && dialog.step == DeleteAccountStep.ConfirmImpact -> "发送中…"
        dialog.busy -> "处理中…"
        dialog.step == DeleteAccountStep.ConfirmImpact -> "发送验证码"
        dialog.step == DeleteAccountStep.VerifyEmail -> "确认注销"
        dialog.step == DeleteAccountStep.RetryCleanup -> "重试清理"
        else -> "重试本机清理"
    }
    val onPrimary = if (dialog.step == DeleteAccountStep.ConfirmImpact) onSendCode else onConfirm
    val canPrimary = if (dialog.step == DeleteAccountStep.ConfirmImpact) {
        dialog.canSendCode
    } else {
        dialog.canConfirmDelete
    }
    val primaryColor =
        if (dialog.step == DeleteAccountStep.ConfirmImpact) colors.primary else colors.danger

    AppDialogCard(
        title = "注销账号",
        confirmText = confirmText,
        confirmColor = primaryColor,
        canDismiss = dialog.canDismiss,
        canConfirm = canPrimary,
        dismissText = if (dialog.cleanupStarted) "稍后处理" else "取消",
        onDismiss = onDismiss,
        onConfirm = onPrimary,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DeleteAccountStepBody(
                dialog = dialog,
                onSendCode = onSendCode,
                onUpdateCode = onUpdateCode,
            )
            dialog.error?.let { err ->
                Text(
                    text = deleteAccountErrorMessage(err),
                    color = colors.danger,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun DeleteAccountStepBody(
    dialog: DeleteAccountDialogState,
    onSendCode: () -> Unit,
    onUpdateCode: (String) -> Unit,
) {
    val colors = LocalTimelineColors.current
    when (dialog.step) {
        DeleteAccountStep.ConfirmImpact -> {
            Text(
                text = "注销将永久删除该账号的云端笔记、标签、个人资料与私有头像，同时清除本机该账号的数据，包括尚未同步的笔记。此操作无法撤销。同一邮箱日后仅可重新注册为新账号。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            if (dialog.email.isNotBlank()) {
                Text(
                    text = "验证邮箱：${dialog.email}",
                    color = colors.muted,
                    fontSize = 13.sp,
                )
            }
        }

        DeleteAccountStep.VerifyEmail -> {
            Text(
                text = "请输入发送至${dialog.email.ifBlank { "绑定邮箱" }}的验证码以确认永久注销。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = dialog.code,
                    onValueChange = onUpdateCode,
                    enabled = !dialog.busy,
                    singleLine = true,
                    placeholder = { Text("输入验证码", color = colors.muted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.ink,
                        unfocusedTextColor = colors.ink,
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.divider,
                        focusedContainerColor = colors.background,
                        unfocusedContainerColor = colors.background,
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSendCode, enabled = dialog.canSendCode) {
                    Text("重发", color = if (dialog.canSendCode) colors.link else colors.muted)
                }
            }
        }

        DeleteAccountStep.RetryCleanup -> {
            Text(
                text = "账号已在服务端冻结，但云端数据或头像清理中途失败。点击「重试清理」可从断点继续完成注销，无需重新验证邮箱。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }

        DeleteAccountStep.LocalCleanupRetry -> {
            Text(
                text = "云端账号已注销。本机数据或登录凭据尚未清理完，请解锁设备后重试。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}

private fun deleteAccountErrorMessage(error: DeleteAccountError): String = when (error) {
    DeleteAccountError.SendCodeFailed -> "验证码发送失败，请检查网络后重试"
    DeleteAccountError.CodeInvalid -> "验证码错误，请核对后重新输入"
    DeleteAccountError.CodeExpired -> "验证码已过期，请点击「重发」重新获取"
    DeleteAccountError.RemoteFailed -> "暂时无法确认注销进度，请重试"
    DeleteAccountError.CleanupInterrupted -> "云端清理中断，已保留断点，请点击「重试清理」"
    DeleteAccountError.LocalCleanupFailed -> "本机清理失败，请重试"
}

@Preview(name = "退出登录弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "退出登录弹窗 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SignOutDialogPreview() {
    val dialog = requireNotNull(ProfilePreviewFixtures.confirmingSignOut().signOutDialog)
    AppDialogPreviewHost {
        SignOutDialogCard(dialog = dialog, onDismiss = {}, onConfirm = {})
    }
}

@Preview(name = "注销影响说明 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "注销影响说明 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun DeleteAccountImpactPreview() {
    val dialog = requireNotNull(ProfilePreviewFixtures.deleteAccountImpact().deleteAccountDialog)
    AppDialogPreviewHost {
        DeleteAccountDialogCard(
            dialog = dialog,
            onSendCode = {},
            onUpdateCode = {},
            onDismiss = {},
            onConfirm = {},
        )
    }
}

@Preview(name = "注销验证码过期 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "注销验证码过期 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun DeleteAccountCodeExpiredPreview() {
    val dialog =
        requireNotNull(ProfilePreviewFixtures.deleteAccountCodeExpired().deleteAccountDialog)
    AppDialogPreviewHost {
        DeleteAccountDialogCard(
            dialog = dialog,
            onSendCode = {},
            onUpdateCode = {},
            onDismiss = {},
            onConfirm = {},
        )
    }
}

@Preview(name = "注销清理中断 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "注销清理中断 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun DeleteAccountCleanupInterruptedPreview() {
    val dialog =
        requireNotNull(ProfilePreviewFixtures.deleteAccountCleanupInterrupted().deleteAccountDialog)
    AppDialogPreviewHost {
        DeleteAccountDialogCard(
            dialog = dialog,
            onSendCode = {},
            onUpdateCode = {},
            onDismiss = {},
            onConfirm = {},
        )
    }
}

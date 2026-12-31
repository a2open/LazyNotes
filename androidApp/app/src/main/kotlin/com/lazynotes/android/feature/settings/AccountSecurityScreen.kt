package com.lazynotes.android.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.profile.components.DeleteAccountDialogCard
import com.lazynotes.android.ui.component.ActionRow
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.DeleteAccountDialogState

/** 账号与安全页纯展示回调集合，由路由绑定至 ViewModel，预览使用默认空实现。 */
internal class AccountSecurityActions(
    /** 返回设置页。 */
    val onBack: () -> Unit = {},
    /** 修改密码入口；未绑定回调时隐藏入口。 */
    val onOpenChangePassword: (() -> Unit)? = null,
    /** 发起永久注销账号流程。 */
    val onRequestDeleteAccount: (() -> Unit)? = null,
    /** 关闭注销账号弹层。 */
    val onDismissDeleteAccountDialog: () -> Unit = {},
    /** 发送或重发注销确认邮箱验证码。 */
    val onSendDeleteCode: () -> Unit = {},
    /** 更新注销确认邮箱验证码输入。 */
    val onUpdateDeleteCode: (String) -> Unit = {},
    /** 确认永久注销或在清理中断后重试续跑。 */
    val onConfirmDeleteAccount: () -> Unit = {},
)

/**
 * 账号与安全纯 UI 页面：展示只读登录邮箱、提供修改密码入口并将不可逆的「注销账号」收纳至更深层级。
 *
 * @param deleteAccountDialog 注销账号二次确认与清理续跑弹窗状态；为空时不展示弹窗。
 */
@Composable
internal fun AccountSecurityScreen(
    email: String,
    deleteAccountDialog: DeleteAccountDialogState? = null,
    actions: AccountSecurityActions = AccountSecurityActions(),
) {
    val colors = LocalTimelineColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "账号与安全", onBack = actions.onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                Spacer(Modifier.height(12.dp))
                Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
                    SecurityEmailRow(email = email)
                    actions.onOpenChangePassword?.let { onChangePassword ->
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 17.dp),
                            color = colors.divider,
                            thickness = 0.5.dp,
                        )
                        ActionRow(title = "修改密码", onClick = onChangePassword)
                    }
                }
                actions.onRequestDeleteAccount?.let { onDeleteAccount ->
                    Spacer(Modifier.height(12.dp))
                    ActionRow(
                        title = "注销账号",
                        showChevron = false,
                        destructive = true,
                        onClick = onDeleteAccount,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    deleteAccountDialog?.let { dialog ->
        AppDialogHost(
            canDismiss = dialog.canDismiss,
            onDismiss = actions.onDismissDeleteAccountDialog
        ) {
            DeleteAccountDialogCard(
                dialog = dialog,
                onSendCode = actions.onSendDeleteCode,
                onUpdateCode = actions.onUpdateDeleteCode,
                onDismiss = actions.onDismissDeleteAccountDialog,
                onConfirm = actions.onConfirmDeleteAccount,
            )
        }
    }
}

@Composable
private fun SecurityEmailRow(email: String) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "登录邮箱", color = colors.ink, fontSize = 16.sp)
        Spacer(Modifier.width(16.dp))
        Text(
            text = email,
            color = colors.muted,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Preview(name = "账号与安全 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun AccountSecurityLightPreview() {
    LazyNotesTheme(darkTheme = false) {
        AccountSecurityScreen(
            email = "xiaoman@example.com",
            actions = AccountSecurityActions(onRequestDeleteAccount = {}),
        )
    }
}

@Preview(
    name = "账号与安全 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun AccountSecurityDarkPreview() {
    LazyNotesTheme(darkTheme = true) {
        AccountSecurityScreen(
            email = "xiaoman@example.com",
            actions = AccountSecurityActions(onRequestDeleteAccount = {}),
        )
    }
}

@Preview(name = "账号与安全 · 含修改密码浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun AccountSecurityWithChangePasswordPreview() {
    LazyNotesTheme(darkTheme = false) {
        AccountSecurityScreen(
            email = "xiaoman@example.com",
            actions = AccountSecurityActions(
                onOpenChangePassword = {},
                onRequestDeleteAccount = {},
            ),
        )
    }
}

import LazyNotesShared
import SwiftUI

/// 账号与安全页事件。未绑定修改密码或注销回调时，隐藏对应入口。
struct AccountSecurityActions {
    var onOpenChangePassword: (() -> Void)? = nil
    var onRequestDeleteAccount: (() -> Void)? = nil
    var onDismissDeleteAccountDialog: () -> Void = {}
    /// 发送或重发注销确认邮箱验证码。
    var onSendDeleteCode: () -> Void = {}
    var onUpdateDeleteCode: (String) -> Void = { _ in }
    /// 确认注销或重试未完成的清理。
    var onConfirmDeleteAccount: () -> Void = {}
}

/// 展示只读登录邮箱及当前账号可用的安全操作。
struct AccountSecurityScreen: View {
    let email: String
    /// 为 `nil` 时隐藏注销弹窗。
    let deleteAccountDialog: DeleteAccountDialogState?
    let actions: AccountSecurityActions

    @Environment(\.timelineColors) private var palette

    init(
        email: String,
        deleteAccountDialog: DeleteAccountDialogState? = nil,
        actions: AccountSecurityActions = AccountSecurityActions()
    ) {
        self.email = email
        self.deleteAccountDialog = deleteAccountDialog
        self.actions = actions
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                VStack(spacing: 0) {
                    SecurityEmailRow(email: email)
                    if let onChangePassword = actions.onOpenChangePassword {
                        Rectangle()
                            .fill(palette.divider)
                            .frame(height: 0.5)
                            .padding(.leading, 17)
                        ActionRow(title: "修改密码", action: onChangePassword)
                    }
                }
                .background(palette.surface)

                if let onDeleteAccount = actions.onRequestDeleteAccount {
                    ActionRow(
                        title: "注销账号",
                        showChevron: false,
                        destructive: true,
                        action: onDeleteAccount
                    )
                }
            }
            .padding(.top, 12)
            .padding(.bottom, 24)
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "账号与安全")
        .modifier(
            DeleteAccountSheetModifier(
                dialog: deleteAccountDialog,
                onSendCode: actions.onSendDeleteCode,
                onUpdateCode: actions.onUpdateDeleteCode,
                onDismiss: actions.onDismissDeleteAccountDialog,
                onConfirm: actions.onConfirmDeleteAccount
            )
        )
    }
}

private struct SecurityEmailRow: View {
    let email: String
    @Environment(\.timelineColors) private var palette

    var body: some View {
        HStack(spacing: 16) {
            Text("登录邮箱")
                .font(.system(size: 16))
                .foregroundStyle(palette.ink)
            Spacer(minLength: 0)
            Text(email)
                .font(.system(size: 14))
                .foregroundStyle(palette.muted)
                .lineLimit(1)
        }
        .padding(.horizontal, 17)
        .padding(.vertical, 15)
        .background(palette.surface)
    }
}

#Preview("账号与安全 · 浅色") {
    NavigationStack {
        AccountSecurityScreen(
            email: "xiaoman@example.com",
            actions: AccountSecurityActions(onRequestDeleteAccount: {})
        )
    }
    .preferredColorScheme(.light)
}

#Preview("账号与安全 · 深色") {
    NavigationStack {
        AccountSecurityScreen(
            email: "xiaoman@example.com",
            actions: AccountSecurityActions(onRequestDeleteAccount: {})
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("账号与安全 · 含修改密码浅色") {
    NavigationStack {
        AccountSecurityScreen(
            email: "xiaoman@example.com",
            actions: AccountSecurityActions(
                onOpenChangePassword: {},
                onRequestDeleteAccount: {}
            )
        )
    }
    .preferredColorScheme(.light)
}

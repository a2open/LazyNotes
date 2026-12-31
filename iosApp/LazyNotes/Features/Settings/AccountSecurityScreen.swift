import LazyNotesShared
import SwiftUI

/// 账号与安全页纯展示回调集合，由路由绑定至 ViewModel，预览使用默认空实现。
struct AccountSecurityActions {
    /// 修改密码入口；未绑定回调时隐藏入口。
    var onOpenChangePassword: (() -> Void)? = nil
    /// 发起永久注销账号流程。
    var onRequestDeleteAccount: (() -> Void)? = nil
    /// 关闭注销账号弹层。
    var onDismissDeleteAccountDialog: () -> Void = {}
    /// 发送或重发注销确认邮箱验证码。
    var onSendDeleteCode: () -> Void = {}
    /// 更新注销确认邮箱验证码输入。
    var onUpdateDeleteCode: (String) -> Void = { _ in }
    /// 确认永久注销或在清理中断后重试续跑。
    var onConfirmDeleteAccount: () -> Void = {}
}

/// 账号与安全纯展示视图：展示只读登录邮箱、提供修改密码入口并将不可逆的「注销账号」收纳至更深层级。
struct AccountSecurityScreen: View {
    let email: String
    /// 注销账号流程弹窗状态；为 `nil` 时不展示弹层。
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

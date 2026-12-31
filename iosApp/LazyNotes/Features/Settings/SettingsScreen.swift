import LazyNotesShared
import SwiftUI

/// 设置页纯展示回调集合，由路由绑定至导航与 ViewModel，预览使用默认空实现。
struct SettingsActions {
    /// 已登录态入口：打开「账号与安全」子页。
    var onOpenAccountSecurity: () -> Void = {}
    /// 点击「关于懒人笔记」打开关于弹窗。
    var onOpenAbout: () -> Void = {}
    /// 已登录态入口：发起退出登录二次确认。
    var onRequestSignOut: (() -> Void)? = nil
    /// 关闭退出登录弹窗。
    var onDismissSignOutDialog: () -> Void = {}
    /// 确认退出登录或重试本机凭据清理。
    var onConfirmSignOut: () -> Void = {}
}

/// 设置纯展示视图：仅接收登录状态、退出弹层状态与版本号，不依赖完整页面状态。
/// 游客态隐藏「账号与安全」及「退出登录」，始终保留「关于懒人笔记」。
struct SettingsScreen: View {
    let signedIn: Bool
    /// 退出登录确认弹窗状态；为 `nil` 时不展示弹窗。
    let signOutDialog: SignOutDialogState?
    let actions: SettingsActions
    let versionName: String
    @Binding var showAboutAlert: Bool

    @Environment(\.timelineColors) private var palette

    init(
        signedIn: Bool,
        signOutDialog: SignOutDialogState? = nil,
        actions: SettingsActions = SettingsActions(),
        versionName: String = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String
            ?? "0.2.0",
        showAboutAlert: Binding<Bool> = .constant(false)
    ) {
        self.signedIn = signedIn
        self.signOutDialog = signOutDialog
        self.actions = actions
        self.versionName = versionName
        self._showAboutAlert = showAboutAlert
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if signedIn {
                    ActionRow(title: "账号与安全", action: actions.onOpenAccountSecurity)
                }

                ActionRow(
                    title: "关于懒人笔记",
                    trailingText: "v\(versionName)",
                    action: actions.onOpenAbout
                )

                if signedIn, let onSignOut = actions.onRequestSignOut {
                    CenteredSettingsActionRow(title: "退出登录", action: onSignOut)
                }
            }
            .padding(.top, 12)
            .padding(.bottom, 24)
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "设置")
        .modifier(
            SignOutAlertModifier(
                dialog: signOutDialog,
                onDismiss: actions.onDismissSignOutDialog,
                onConfirm: actions.onConfirmSignOut
            )
        )
        .alert("懒人笔记", isPresented: $showAboutAlert) {
            Button("知道了", role: .cancel) {}
        } message: {
            Text("版本 \(versionName)\n像给自己发消息一样，随手记下灵感与生活，离线可用，之后再慢慢整理。")
        }
    }
}

private struct CenteredSettingsActionRow: View {
    let title: String
    let action: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(palette.ink)
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 17)
                .padding(.vertical, 15)
                .background(palette.surface)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

#Preview("设置 · 已登录浅色") {
    NavigationStack {
        SettingsScreen(
            signedIn: true,
            actions: SettingsActions(onRequestSignOut: {}),
            versionName: "0.2.0"
        )
    }
    .preferredColorScheme(.light)
}

#Preview("设置 · 已登录深色") {
    NavigationStack {
        SettingsScreen(
            signedIn: true,
            actions: SettingsActions(onRequestSignOut: {}),
            versionName: "0.2.0"
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("设置 · 游客浅色") {
    NavigationStack {
        SettingsScreen(signedIn: false, versionName: "0.2.0")
    }
    .preferredColorScheme(.light)
}

#Preview("设置 · 游客深色") {
    NavigationStack {
        SettingsScreen(signedIn: false, versionName: "0.2.0")
    }
    .preferredColorScheme(.dark)
}

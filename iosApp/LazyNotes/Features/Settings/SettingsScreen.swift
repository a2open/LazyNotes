import LazyNotesShared
import SwiftUI

/// 设置页事件。
struct SettingsActions {
    var onOpenAccountSecurity: () -> Void = {}
    var onOpenAbout: () -> Void = {}
    /// 仅在已登录且提供回调时显示退出入口。
    var onRequestSignOut: (() -> Void)? = nil
    var onDismissSignOutDialog: () -> Void = {}
    /// 确认退出或重试清理本机凭据。
    var onConfirmSignOut: () -> Void = {}
}

/// 游客态隐藏「账号与安全」及「退出登录」，始终保留「关于懒人笔记」。
struct SettingsScreen: View {
    let signedIn: Bool
    /// 为 `nil` 时隐藏退出确认弹窗。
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

import SwiftUI
import LazyNotesShared

/// 个人主页纯展示视图：不依赖 ViewModel 或数据库，便于 SwiftUI `#Preview` 覆盖游客与已登录多状态。
struct ProfileScreen: View {
    let state: profile.ProfileState
    let actions: ProfileActions
    @Binding var showAboutAlert: Bool

    @Environment(\.timelineColors) private var palette

    init(
        state: profile.ProfileState,
        actions: ProfileActions = ProfileActions(),
        showAboutAlert: Binding<Bool> = .constant(false)
    ) {
        self.state = state
        self.actions = actions
        self._showAboutAlert = showAboutAlert
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                ProfileHeaderCard(
                    identity: state.identity,
                    stats: state.stats,
                    onRetryStats: actions.onRetryStats
                )

                if let errorText = inlineErrorText {
                    Text(errorText)
                        .font(.system(size: 13))
                        .foregroundStyle(palette.danger)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 17)
                }

                if state.deletionPostponed, let resume = actions.onRequestDeleteAccount {
                    ActionRow(title: "继续清理注销账号", action: resume)
                } else if state.identity.signedIn {
                    signedInSections
                } else {
                    guestAuthSections
                }

                ActionRow(title: "关于懒人笔记", action: actions.onOpenAbout)
            }
            .padding(.top, 12)
            .padding(.bottom, 24)
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "个人主页")
        .modifier(
            NicknameEditorSheetModifier(
                draft: state.nicknameDraft,
                saving: state.savingNickname,
                canSave: state.canSaveNickname,
                error: state.error,
                onUpdateDraft: actions.onUpdateNicknameDraft,
                onDismiss: actions.onDismissNicknameEditor,
                onSave: actions.onSaveNickname
            )
        )
        .modifier(
            SignOutAlertModifier(
                dialog: state.signOutDialog,
                onDismiss: actions.onDismissSignOutDialog,
                onConfirm: actions.onConfirmSignOut
            )
        )
        .modifier(
            DeleteAccountSheetModifier(
                dialog: state.deleteAccountDialog,
                onSendCode: actions.onSendDeleteCode,
                onUpdateCode: actions.onUpdateDeleteCode,
                onDismiss: actions.onDismissDeleteAccountDialog,
                onConfirm: actions.onConfirmDeleteAccount
            )
        )
        .alert("懒人笔记", isPresented: $showAboutAlert) {
            Button("知道了", role: .cancel) {}
        } message: {
            Text("版本 \(appVersionText)\n像给自己发消息一样，随手记下灵感与生活，离线可用，之后再慢慢整理。")
        }
    }

    @ViewBuilder
    private var guestAuthSections: some View {
        if actions.onOpenLogin != nil || actions.onOpenRegister != nil {
            VStack(spacing: 0) {
                if let onLogin = actions.onOpenLogin {
                    ActionRow(title: "登录", action: onLogin)
                }
                if actions.onOpenLogin != nil && actions.onOpenRegister != nil {
                    sectionDivider
                }
                if let onRegister = actions.onOpenRegister {
                    ActionRow(title: "注册新账号", action: onRegister)
                }
            }
            .background(palette.surface)
        }
    }

    @ViewBuilder
    private var signedInSections: some View {
        VStack(spacing: 0) {
            ActionRow(
                title: "头像",
                trailingText: state.uploadingAvatar ? "更新中…" : "更换",
                enabled: state.canEditProfile,
                action: actions.onPickAvatar
            )
            sectionDivider
            ActionRow(
                title: "昵称",
                trailingText: state.identity.nicknameSummary,
                enabled: state.canEditProfile,
                action: actions.onOpenNicknameEditor
            )
        }
        .background(palette.surface)

        if state.syncStatus == .ReauthenticationRequired, let relogin = actions.onOpenLogin {
            ActionRow(title: "重新登录", trailingText: "会话已失效", action: relogin)
        }

        if let onSync = actions.onRequestManualSync {
            ActionRow(
                title: state.syncStatus == .Failed ? "重试同步" : "手动同步",
                trailingText: syncStatusLabel,
                enabled: state.syncStatus != .Syncing,
                action: onSync
            )
        }

        if actions.onOpenChangePassword != nil || actions.onRequestSignOut != nil || actions.onRequestDeleteAccount != nil {
            accountActionsGroup
        }
    }

    private var accountActionsGroup: some View {
        VStack(spacing: 0) {
            if let onChangePassword = actions.onOpenChangePassword {
                ActionRow(title: "修改密码", action: onChangePassword)
            }
            if let onSignOut = actions.onRequestSignOut {
                if actions.onOpenChangePassword != nil { sectionDivider }
                ActionRow(title: "退出登录", showChevron: false, action: onSignOut)
            }
            if let onDeleteAccount = actions.onRequestDeleteAccount {
                if actions.onOpenChangePassword != nil || actions.onRequestSignOut != nil { sectionDivider }
                ActionRow(title: "注销账号", showChevron: false, destructive: true, action: onDeleteAccount)
            }
        }
        .background(palette.surface)
    }

    private var sectionDivider: some View {
        Rectangle()
            .fill(palette.divider)
            .frame(height: 0.5)
            .padding(.leading, 17)
    }

    private var inlineErrorText: String? {
        switch state.error {
        case .AvatarUploadFailed: "头像更新失败，已保留原头像"
        case .SyncUnavailable: "当前不可同步，请检查网络或重新登录"
        default: nil
        }
    }

    private var syncStatusLabel: String {
        switch state.syncStatus {
        case .Idle: "已同步"
        case .Syncing: "同步中…"
        case .Offline: "离线"
        case .Failed: "同步失败"
        case .ReauthenticationRequired: "请重新登录"
        }
    }

    private var appVersionText: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.2.0"
    }
}

private func profilePreviewActions(signedIn: Bool) -> ProfileActions {
    if signedIn {
        return ProfileActions(
            onRequestManualSync: {},
            onOpenLogin: {},
            onOpenChangePassword: {},
            onRequestSignOut: {},
            onRequestDeleteAccount: {}
        )
    }
    return ProfileActions(onOpenLogin: {}, onOpenRegister: {})
}

#Preview("个人主页 · 游客浅色") {
    NavigationStack {
        ProfileScreen(
            state: profile.ProfilePreviewFixtures.shared.guest(),
            actions: profilePreviewActions(signedIn: false)
        )
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 游客深色") {
    NavigationStack {
        ProfileScreen(
            state: profile.ProfilePreviewFixtures.shared.guest(),
            actions: profilePreviewActions(signedIn: false)
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 已登录未设昵称浅色") {
    let state = profile.ProfilePreviewFixtures.shared.signedInDefaultNickname()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 已登录小满浅色") {
    let state = profile.ProfilePreviewFixtures.shared.signedInNamed()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 已登录小满深色") {
    let state = profile.ProfilePreviewFixtures.shared.signedInNamed()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 同步与头像失败浅色") {
    let state = profile.ProfilePreviewFixtures.shared.syncFailedWithAvatarError()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 同步与头像失败深色") {
    let state = profile.ProfilePreviewFixtures.shared.syncFailedWithAvatarError()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 稍后清理") {
    NavigationStack {
        ProfileScreen(
            state: profile.ProfilePreviewFixtures.shared.deletionPostponed(),
            actions: ProfileActions(onRequestDeleteAccount: {})
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 会话失效浅色") {
    NavigationStack {
        ProfileScreen(
            state: profile.ProfilePreviewFixtures.shared.reauthenticationRequired(),
            actions: profilePreviewActions(signedIn: true)
        )
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 会话失效深色") {
    NavigationStack {
        ProfileScreen(
            state: profile.ProfilePreviewFixtures.shared.reauthenticationRequired(),
            actions: profilePreviewActions(signedIn: true)
        )
    }
    .preferredColorScheme(.dark)
}

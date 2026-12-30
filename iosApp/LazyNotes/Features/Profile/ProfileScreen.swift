import LazyNotesShared
import SwiftUI

/// 个人主页纯展示视图：不依赖 ViewModel 或数据库，仅渲染身份顶卡、空间统计、
/// 同步状态、游客「登录/注册」、注销续跑提醒与「设置」入口。
struct ProfileScreen: View {
    let state: ProfileState
    let actions: ProfileActions
    /// 本页展示的注销清理续跑弹层；路由层仅在从本页唤起续跑时传入，避免与账号安全页产生双弹窗。
    let deleteAccountDialog: DeleteAccountDialogState?

    @Environment(\.timelineColors) private var palette

    init(
        state: ProfileState,
        actions: ProfileActions = ProfileActions(),
        deleteAccountDialog: DeleteAccountDialogState? = nil
    ) {
        self.state = state
        self.actions = actions
        self.deleteAccountDialog = deleteAccountDialog
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                ProfileHeaderCard(
                    identity: state.identity,
                    stats: state.stats,
                    onRetryStats: actions.onRetryStats,
                    onOpenProfileInfo: state.identity.signedIn ? actions.onOpenProfileInfo : nil
                )

                if state.error == .syncUnavailable {
                    Text("当前不可同步，请检查网络或重新登录")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.danger)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 17)
                }

                if state.deletionPostponed, let resume = actions.onRequestDeleteAccount {
                    ActionRow(title: "继续清理注销账号", action: resume)
                } else if state.identity.signedIn {
                    signedInSyncSections
                } else if let onAuth = actions.onOpenAuth {
                    ActionRow(title: "登录/注册", action: onAuth)
                }

                VStack(spacing: 0) {
                    ActionRow(
                        title: "查看聊天记录",
                        systemImage: "magnifyingglass",
                        action: actions.onOpenSearch
                    )
                    Rectangle()
                        .fill(palette.divider)
                        .frame(height: 0.5)
                        .padding(.leading, 53)
                    ActionRow(
                        title: "标签管理",
                        systemImage: "tag",
                        action: actions.onOpenTagManagement
                    )
                }
                .background(palette.surface)

                ActionRow(title: "设置", action: actions.onOpenSettings)
            }
            .padding(.top, 12)
            .padding(.bottom, 24)
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "个人主页")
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

    @ViewBuilder
    private var signedInSyncSections: some View {
        if state.syncStatus == .reauthenticationRequired, let relogin = actions.onOpenAuth {
            ActionRow(title: "重新登录", trailingText: "会话已失效", action: relogin)
        }

        if let onSync = actions.onRequestManualSync {
            ActionRow(
                title: state.syncStatus == .failed ? "重试同步" : "手动同步",
                trailingText: syncStatusLabel,
                enabled: state.syncStatus != .syncing,
                action: onSync
            )
        }
    }

    private var syncStatusLabel: String {
        switch state.syncStatus {
        case .idle: "已同步"
        case .syncing: "同步中…"
        case .offline: "离线"
        case .failed: "同步失败"
        case .contentRejected: "请检查标签或正文"
        case .conflict: "同步异常，操作冲突"
        case .reauthenticationRequired: "请重新登录"
        }
    }
}

private func profilePreviewActions(signedIn: Bool) -> ProfileActions {
    if signedIn {
        return ProfileActions(
            onOpenProfileInfo: {},
            onOpenAuth: {},
            onRequestManualSync: {},
            onRequestDeleteAccount: {}
        )
    }
    return ProfileActions(onOpenAuth: {})
}

#Preview("个人主页 · 游客浅色") {
    NavigationStack {
        ProfileScreen(
            state: ProfilePreviewFixtures.shared.guest(),
            actions: profilePreviewActions(signedIn: false)
        )
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 游客深色") {
    NavigationStack {
        ProfileScreen(
            state: ProfilePreviewFixtures.shared.guest(),
            actions: profilePreviewActions(signedIn: false)
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 已登录未设昵称浅色") {
    let state = ProfilePreviewFixtures.shared.signedInDefaultNickname()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 已登录小满浅色") {
    let state = ProfilePreviewFixtures.shared.signedInNamed()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 已登录小满深色") {
    let state = ProfilePreviewFixtures.shared.signedInNamed()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 同步失败浅色") {
    let state = ProfilePreviewFixtures.shared.syncFailedWithAvatarError()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 同步失败深色") {
    let state = ProfilePreviewFixtures.shared.syncFailedWithAvatarError()
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 稍后清理") {
    NavigationStack {
        ProfileScreen(
            state: ProfilePreviewFixtures.shared.deletionPostponed(),
            actions: ProfileActions(onRequestDeleteAccount: {})
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 会话失效浅色") {
    NavigationStack {
        ProfileScreen(
            state: ProfilePreviewFixtures.shared.reauthenticationRequired(),
            actions: profilePreviewActions(signedIn: true)
        )
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 会话失效深色") {
    NavigationStack {
        ProfileScreen(
            state: ProfilePreviewFixtures.shared.reauthenticationRequired(),
            actions: profilePreviewActions(signedIn: true)
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("个人主页 · 内容被拒") {
    let state = ProfilePreviewFixtures.shared.syncRejected(conflict: false)
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.light)
}

#Preview("个人主页 · 操作冲突") {
    let state = ProfilePreviewFixtures.shared.syncRejected(conflict: true)
    NavigationStack {
        ProfileScreen(state: state, actions: profilePreviewActions(signedIn: true))
    }
    .preferredColorScheme(.dark)
}

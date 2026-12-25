import SwiftUI
import LazyNotesShared

/// 个人信息页纯展示回调集合，由路由绑定至 ViewModel，预览使用默认空实现。
struct ProfileInfoActions {
    /// 点击头像行拉起系统相册选图。
    var onPickAvatar: () -> Void = {}
    /// 点击昵称行打开昵称编辑弹层。
    var onOpenNicknameEditor: () -> Void = {}
    /// 更新昵称输入框内容。
    var onUpdateNicknameDraft: (String) -> Void = { _ in }
    /// 关闭昵称编辑弹层，不保存改动。
    var onDismissNicknameEditor: () -> Void = {}
    /// 保存昵称修改；留空时恢复默认标题与称呼。
    var onSaveNickname: () -> Void = {}
}

/// 个人信息纯展示视图：集中管理已登录账号的头像、昵称与只读邮箱展示。
/// 离线或会话失效时页面仍可读，编辑行禁用并给出原因说明。
struct ProfileInfoScreen: View {
    let state: profile.ProfileState
    let actions: ProfileInfoActions

    @Environment(\.timelineColors) private var palette

    init(
        state: profile.ProfileState,
        actions: ProfileInfoActions = ProfileInfoActions()
    ) {
        self.state = state
        self.actions = actions
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 10) {
                VStack(spacing: 0) {
                    ProfileAvatarRow(
                        avatarPath: state.identity.avatarPath,
                        uploading: state.uploadingAvatar,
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
                    sectionDivider
                    ProfileReadOnlyRow(
                        title: "邮箱",
                        value: state.identity.email ?? ""
                    )
                }
                .background(palette.surface)

                if let feedback = feedbackMessage {
                    Text(feedback.text)
                        .font(.system(size: 13))
                        .foregroundStyle(feedback.isError ? palette.danger : palette.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 17)
                }
            }
            .padding(.top, 12)
            .padding(.bottom, 24)
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "个人信息")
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
    }

    private var sectionDivider: some View {
        Rectangle()
            .fill(palette.divider)
            .frame(height: 0.5)
            .padding(.leading, 17)
    }

    private var feedbackMessage: (text: String, isError: Bool)? {
        if state.error == .AvatarUploadFailed {
            return ("头像更新失败，已保留原头像", true)
        }
        if !state.canEditProfile && !state.uploadingAvatar && !state.savingNickname {
            let reason = state.syncStatus == .ReauthenticationRequired
                ? "会话已失效，请重新登录后修改资料"
                : "当前离线，恢复网络后可修改资料"
            return (reason, false)
        }
        return nil
    }
}

private struct ProfileAvatarRow: View {
    let avatarPath: String?
    let uploading: Bool
    let enabled: Bool
    let action: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        Button(action: action) {
            HStack(spacing: 0) {
                Text("头像")
                    .font(.system(size: 16))
                    .foregroundStyle(palette.ink)
                Spacer(minLength: 10)
                if uploading {
                    Text("更新中…")
                        .font(.system(size: 14))
                        .foregroundStyle(palette.muted)
                        .padding(.trailing, 10)
                }
                UserAvatar(avatarPath: avatarPath, size: 44, cornerRadius: 6)
                    .accessibilityLabel("用户头像")
                Image(systemName: "chevron.right")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(palette.muted)
                    .padding(.leading, 8)
            }
            .padding(.horizontal, 17)
            .padding(.vertical, 12)
            .background(palette.surface)
            .opacity(enabled ? 1.0 : 0.5)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

private struct ProfileReadOnlyRow: View {
    let title: String
    let value: String

    @Environment(\.timelineColors) private var palette

    var body: some View {
        HStack(spacing: 16) {
            Text(title)
                .font(.system(size: 16))
                .foregroundStyle(palette.ink)
            Spacer(minLength: 0)
            Text(value)
                .font(.system(size: 14))
                .foregroundStyle(palette.muted)
                .lineLimit(1)
        }
        .padding(.horizontal, 17)
        .padding(.vertical, 15)
        .background(palette.surface)
    }
}

#Preview("个人信息 · 已设昵称浅色") {
    NavigationStack {
        ProfileInfoScreen(state: profile.ProfilePreviewFixtures.shared.signedInNamed())
    }
    .preferredColorScheme(.light)
}

#Preview("个人信息 · 已设昵称深色") {
    NavigationStack {
        ProfileInfoScreen(state: profile.ProfilePreviewFixtures.shared.signedInNamed())
    }
    .preferredColorScheme(.dark)
}

#Preview("个人信息 · 头像失败浅色") {
    NavigationStack {
        ProfileInfoScreen(state: profile.ProfilePreviewFixtures.shared.syncFailedWithAvatarError())
    }
    .preferredColorScheme(.light)
}

#Preview("个人信息 · 离线只读深色") {
    NavigationStack {
        ProfileInfoScreen(state: profile.ProfilePreviewFixtures.shared.offlineSignedIn())
    }
    .preferredColorScheme(.dark)
}

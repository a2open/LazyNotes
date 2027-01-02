import LazyNotesShared
import SwiftUI

/// 个人主页路由容器：首次显示时创建 `ProfileViewModel`，负责状态订阅与二级导航（个人信息、登录/注册、设置）。
/// 仅在从本页唤起「继续清理注销账号」时展示注销弹层，避免与导航栈上方的账号安全页重叠弹窗。
struct ProfileRoute: View {
    var onOpenProfileInfo: () -> Void = {}
    /// 导航至登录或注册页回调，参数为是否默认进入注册模式，默认空操作。
    var onOpenAuth: (Bool) -> Void = { _ in }
    var onOpenSearch: () -> Void = {}
    var onOpenTagManagement: () -> Void = {}
    var onOpenSettings: () -> Void = {}

    @Environment(\.appContainer) private var appContainer
    @State private var presentingDeleteResume = false

    var body: some View {
        let authConfigured = appContainer.accountStore?.isConfigured == true
        ViewModelHost({ ProfileViewModel(container: appContainer) }) { model in
            ProfileScreen(
                state: model.state,
                actions: ProfileActions(
                    onOpenProfileInfo: onOpenProfileInfo,
                    onOpenAuth: authConfigured ? { onOpenAuth(false) } : nil,
                    onRequestManualSync: model.requestManualSync,
                    onRetryStats: model.retryStats,
                    onOpenSettings: onOpenSettings,
                    onOpenSearch: onOpenSearch,
                    onOpenTagManagement: onOpenTagManagement,
                    onRequestDeleteAccount: {
                        presentingDeleteResume = true
                        model.requestDeleteAccount()
                    },
                    onDismissDeleteAccountDialog: {
                        presentingDeleteResume = false
                        model.dismissDeleteAccountDialog()
                    },
                    onSendDeleteCode: model.sendDeleteCode,
                    onUpdateDeleteCode: model.updateDeleteCode,
                    onConfirmDeleteAccount: model.confirmDeleteAccount
                ),
                deleteAccountDialog: presentingDeleteResume ? model.state.deleteAccountDialog : nil
            )
            .task {
                await model.observe()
            }
            .onChange(of: model.state.deleteAccountDialog == nil) { isNil in
                if isNil {
                    presentingDeleteResume = false
                }
            }
        }
    }
}

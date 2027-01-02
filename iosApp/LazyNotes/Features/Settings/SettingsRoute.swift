import LazyNotesShared
import SwiftUI

/// 设置页路由容器：绑定 `ProfileViewModel`（关闭空间统计订阅）与「关于」弹窗局部状态。
struct SettingsRoute: View {
    var onOpenAccountSecurity: () -> Void = {}

    @Environment(\.appContainer) private var appContainer
    @State private var showAboutAlert = false

    var body: some View {
        ViewModelHost({
            ProfileViewModel(
                container: appContainer,
                observeStats: false,
                observeExitDialogs: true
            )
        }) { model in
            SettingsScreen(
                signedIn: model.state.identity.signedIn,
                signOutDialog: model.state.signOutDialog,
                actions: SettingsActions(
                    onOpenAccountSecurity: onOpenAccountSecurity,
                    onOpenAbout: { showAboutAlert = true },
                    onRequestSignOut: model.requestSignOut,
                    onDismissSignOutDialog: model.dismissSignOutDialog,
                    onConfirmSignOut: model.confirmSignOut
                ),
                showAboutAlert: $showAboutAlert
            )
            .task {
                await model.observe()
            }
        }
    }
}

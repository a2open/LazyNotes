import LazyNotesShared
import SwiftUI

/// 账号与安全路由容器：仅订阅账号邮箱与注销弹层状态，离页时由视图模型释放未确认弹层。
struct AccountSecurityRoute: View {
    @Environment(\.appContainer) private var appContainer

    @State private var passwordStore: ChangePasswordStore?

    var body: some View {
        ViewModelHost({
            ProfileViewModel(
                container: appContainer,
                observeStats: false,
                observeExitDialogs: true
            )
        }) { model in
            AccountSecurityScreen(
                email: model.state.identity.email ?? "",
                deleteAccountDialog: model.state.deleteAccountDialog,
                actions: AccountSecurityActions(
                    onOpenChangePassword: appContainer.accountStore == nil
                        ? nil
                        : { passwordStore = appContainer.createChangePassword() },
                    onRequestDeleteAccount: model.requestDeleteAccount,
                    onDismissDeleteAccountDialog: model.dismissDeleteAccountDialog,
                    onSendDeleteCode: model.sendDeleteCode,
                    onUpdateDeleteCode: model.updateDeleteCode,
                    onConfirmDeleteAccount: model.confirmDeleteAccount
                )
            )
            .sheet(
                isPresented: Binding(
                    get: { passwordStore != nil },
                    set: { if !$0 { passwordStore = nil } }
                )
            ) {
                if let store = passwordStore {
                    ChangePasswordDialog(store: store)
                }
            }
            .task {
                await model.observe()
            }
        }
    }
}

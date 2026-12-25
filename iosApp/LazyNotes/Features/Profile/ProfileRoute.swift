import PhotosUI
import SwiftUI
import LazyNotesShared

/// 个人主页路由容器：首次显示时创建 `ProfileViewModel`，负责状态订阅、原生相册选图与「关于」弹窗状态。
struct ProfileRoute: View {
    var onOpenAuth: (Bool) -> Void = { _ in }

    @Environment(\.accountStore) private var accountStore
    @State private var showAboutAlert = false
    @State private var showPhotoPicker = false
    @State private var selectedPhotoItem: PhotosPickerItem?

    var body: some View {
        let authConfigured = accountStore?.isConfigured == true
        ViewModelHost({ ProfileViewModel(accountStore: accountStore) }) { model in
            ProfileScreen(
                state: model.state,
                actions: ProfileActions(
                    onPickAvatar: { showPhotoPicker = true },
                    onOpenNicknameEditor: model.openNicknameEditor,
                    onUpdateNicknameDraft: model.updateNicknameDraft,
                    onDismissNicknameEditor: model.dismissNicknameEditor,
                    onSaveNickname: model.saveNickname,
                    onRequestManualSync: model.requestManualSync,
                    onRetryStats: model.retryStats,
                    onOpenAbout: { showAboutAlert = true },
                    onOpenLogin: authConfigured ? { onOpenAuth(false) } : nil,
                    onOpenRegister: authConfigured ? { onOpenAuth(true) } : nil,
                    onRequestSignOut: model.requestSignOut,
                    onDismissSignOutDialog: model.dismissSignOutDialog,
                    onConfirmSignOut: model.confirmSignOut,
                    onRequestDeleteAccount: model.requestDeleteAccount,
                    onDismissDeleteAccountDialog: model.dismissDeleteAccountDialog,
                    onSendDeleteCode: model.sendDeleteCode,
                    onUpdateDeleteCode: model.updateDeleteCode,
                    onConfirmDeleteAccount: model.confirmDeleteAccount
                ),
                showAboutAlert: $showAboutAlert
            )
            .task {
                await model.observe()
            }
            .photosPicker(
                isPresented: $showPhotoPicker,
                selection: $selectedPhotoItem,
                matching: .images
            )
            .onChange(of: selectedPhotoItem) { _, item in
                guard let item else { return }
                selectedPhotoItem = nil
                Task {
                    let data = try? await item.loadTransferable(type: Data.self)
                    await model.replaceAvatar(imageData: data)
                }
            }
        }
    }
}

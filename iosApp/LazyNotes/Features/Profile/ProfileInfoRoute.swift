import PhotosUI
import SwiftUI
import LazyNotesShared

/// 个人信息路由容器：仅订阅账号资料与编辑态，关闭空间统计与退出弹层订阅以减少无关开销。
struct ProfileInfoRoute: View {
    @Environment(\.accountStore) private var accountStore
    @State private var showPhotoPicker = false
    @State private var selectedPhotoItem: PhotosPickerItem?

    var body: some View {
        ViewModelHost({
            ProfileViewModel(
                accountStore: accountStore,
                observeStats: false,
                observeExitDialogs: false
            )
        }) { model in
            ProfileInfoScreen(
                state: model.state,
                actions: ProfileInfoActions(
                    onPickAvatar: { showPhotoPicker = true },
                    onOpenNicknameEditor: model.openNicknameEditor,
                    onUpdateNicknameDraft: model.updateNicknameDraft,
                    onDismissNicknameEditor: model.dismissNicknameEditor,
                    onSaveNickname: model.saveNickname
                )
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

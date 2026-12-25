import PhotosUI
import SwiftUI
import LazyNotesShared

/// 登录与注册路由容器：首次显示时创建 `AuthViewModel`，绑定系统相册选图器。
/// 登录或注册成功后应用级 `sessionKey` 变化会自动重建根导航回到首页。
struct AuthRoute: View {
    let register: Bool

    @Environment(\.accountStore) private var accountStore
    @State private var showPhotoPicker = false
    @State private var selectedPhotoItem: PhotosPickerItem?

    var body: some View {
        ViewModelHost({
            AuthViewModel(
                accountStore: accountStore,
                initialMode: register ? .Register : .Login
            )
        }) { model in
            AuthScreen(
                state: model.state,
                actions: AuthActions(
                    onSwitchMode: model.switchMode,
                    onUpdateEmail: model.updateEmail,
                    onUpdatePassword: model.updatePassword,
                    onUpdateVerificationCode: model.updateVerificationCode,
                    onSendVerificationCode: model.sendVerificationCode,
                    onUpdateNickname: model.updateNickname,
                    onPickAvatar: { showPhotoPicker = true },
                    onClearAvatar: model.clearAvatar,
                    onSubmit: model.submit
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

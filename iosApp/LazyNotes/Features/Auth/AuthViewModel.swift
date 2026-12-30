import Combine
import Foundation
import LazyNotesShared

/// 登录与注册视图模型：订阅共享层 `AuthStore`，页面释放时在主线程关闭 Store 并回收未提交的头像缓存。
@MainActor
final class AuthViewModel: ObservableObject {
    private let store: AuthStore
    @Published private(set) var state: AuthState

    init(accountStore: AccountStore?, initialMode: AuthMode) {
        let created = IosAccount.shared.createAuth(
            accountStore: accountStore,
            initialMode: initialMode
        )
        self.store = created
        self.state = created.state.value
    }

    isolated deinit {
        store.close()
    }

    /// 持续收集认证表单状态流，随所属视图 `.task` 取消自动退订。
    func observe() async {
        await store.state.observe { next in
            state = next
        }
    }

    func switchMode() { store.switchMode() }
    func updateEmail(_ input: String) { store.updateEmail(input: input) }
    func updatePassword(_ input: String) { store.updatePassword(input: input) }
    func updateVerificationCode(_ input: String) { store.updateVerificationCode(input: input) }
    func sendVerificationCode() { store.sendVerificationCode() }
    func updateNickname(_ input: String) { store.updateNickname(input: input) }
    func clearAvatar() { store.clearAvatar() }
    func submit() { store.submit() }

    /// 在后台生成头像缩略图后交给共享层暂存，供注册成功后异步上传。
    func replaceAvatar(imageData: Data?) async {
        guard let path = await AvatarThumbnailCache.store(imageData) else { return }
        store.replaceAvatar(sourcePath: path)
    }
}

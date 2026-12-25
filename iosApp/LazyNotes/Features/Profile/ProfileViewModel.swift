import Foundation
import Observation
import LazyNotesShared

/// 个人主页及子页（个人信息、设置、账号与安全）视图模型：
/// 订阅共享层 `ProfileStore`，页面销毁时在主线程释放 Store。
@MainActor
@Observable
final class ProfileViewModel {
    private let store: profile.ProfileStore
    private(set) var state: profile.ProfileState

    /// 创建个人主页或子页视图模型；子页关闭统计订阅以避免重复查询。
    init(
        accountStore: account.AccountStore? = nil,
        observeStats: Bool = true,
        observeExitDialogs: Bool = true
    ) {
        let created = profile.IosProfile.shared.create(
            accountStore: accountStore,
            observeStats: observeStats,
            observeExitDialogs: observeExitDialogs,
            onRequestSync: { accountStore?.requestSync() }
        )
        self.store = created
        self.state = created.state.value
    }

    isolated deinit {
        store.close()
    }

    /// 持续收集个人主页状态流，随所属视图 `.task` 取消自动退订。
    func observe() async {
        await store.state.observe { next in
            state = next
        }
    }

    func openNicknameEditor() { store.openNicknameEditor() }
    func updateNicknameDraft(_ text: String) { store.updateNicknameDraft(input: text) }
    func dismissNicknameEditor() { store.dismissNicknameEditor() }
    func saveNickname() { store.saveNickname() }

    /// 请求当前会话立即同步。
    func requestManualSync() { store.requestManualSync() }
    func retryStats() { store.retryStats() }
    func requestSignOut() { store.requestSignOut() }
    func dismissSignOutDialog() { store.dismissSignOutDialog() }
    func confirmSignOut() { store.confirmSignOut() }
    func requestDeleteAccount() { store.requestDeleteAccount() }
    func dismissDeleteAccountDialog() { store.dismissDeleteAccountDialog() }
    func sendDeleteCode() { store.sendDeleteCode() }
    func updateDeleteCode(_ input: String) { store.updateDeleteCode(input: input) }
    func confirmDeleteAccount() { store.confirmDeleteAccount() }

    /// 后台生成头像缩略图，失败时沿用共享层的错误提示。
    func replaceAvatar(imageData: Data?) async {
        let path = await AvatarThumbnailCache.store(imageData)
        store.replaceAvatar(sourcePath: path ?? "")
    }
}

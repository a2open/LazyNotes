import LazyNotesShared
import SwiftUI

/// 进程级应用依赖容器：私有封装 `AccountStore`，
/// 仅向业务页面与 ViewModel 暴露只读账号摘要与共享 Store 工厂，隔离根级生命周期和全局弹窗能力。
struct AppContainer: @unchecked Sendable {
    private let accountStore: AccountStore?

    init(accountStore: AccountStore? = nil) {
        self.accountStore = accountStore
    }

    /// 当前构建是否已配置有效的云端认证环境，用于控制登录/注册入口显隐。
    var isAuthConfigured: Bool {
        accountStore?.isConfigured == true
    }

    /// 当前是否存在可用账号协调器以支持打开改密流程。
    var canChangePassword: Bool {
        accountStore != nil
    }

    /// 当前已缓存的只读账号状态快照，供时间线顶栏首帧展示。
    var currentAccountState: AccountState? {
        accountStore?.state.value
    }

    /// 持续收集只读账号状态流，随所属视图 `.task` 取消自动退订。
    @MainActor
    func observeAccountState(_ receive: @MainActor (AccountState?) -> Void) async {
        guard let accountStore else { return }
        await accountStore.state.observe(receive)
    }

    @MainActor
    func createTimelineStore(replaceDraft: @escaping (String) -> Void) -> TimelineStore {
        IosTimeline.shared.create(accountStore: accountStore, replaceDraft: replaceDraft)
    }

    @MainActor
    func createProfileStore(
        observeStats: Bool = true,
        observeExitDialogs: Bool = true
    ) -> ProfileStore {
        let account = accountStore
        return IosProfile.shared.create(
            accountStore: account,
            observeStats: observeStats,
            observeExitDialogs: observeExitDialogs,
            onRequestSync: { account?.requestSync() }
        )
    }

    @MainActor
    func createAuthStore(initialMode: AuthMode) -> AuthStore {
        IosAccount.shared.createAuth(accountStore: accountStore, initialMode: initialMode)
    }

    @MainActor
    func createSearchStore(initialTagId: String?) -> SearchStore {
        IosSearch.shared.create(initialTagId: initialTagId, accountStore: accountStore)
    }

    @MainActor
    func createTagManagementStore() -> TagManagementStore {
        IosTags.shared.createManagement(accountStore: accountStore)
    }

    @MainActor
    func createNoteTagEditorStore(noteId: String) -> NoteTagEditorStore {
        IosTags.shared.createEditor(noteId: noteId, accountStore: accountStore)
    }

    @MainActor
    func createChangePassword() -> ChangePasswordStore? {
        accountStore?.createChangePassword()
    }
}

extension EnvironmentValues {
    /// 进程级应用依赖容器；默认返回无账号会话的游客容器。
    @Entry var appContainer = AppContainer()
}

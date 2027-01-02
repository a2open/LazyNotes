import LazyNotesShared
import SwiftUI

/// 进程级应用依赖容器：集中持有 `AccountStore`，并为各页面模型提供统一的共享 Store 工厂。
struct AppContainer: @unchecked Sendable {
    /// 进程级账号会话协调器；预览或调试自检环境为 `nil`（保持游客模式）。
    let accountStore: AccountStore?

    init(accountStore: AccountStore? = nil) {
        self.accountStore = accountStore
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

    @MainActor
    func close() {
        accountStore?.close()
    }
}

extension EnvironmentValues {
    /// 进程级应用依赖容器；默认返回无账号会话的游客容器。
    @Entry var appContainer = AppContainer()
}

import Foundation
import Observation
import LazyNotesShared

/// 标签管理页视图模型：通过 Swift Export 消费 `TagManagementStore.state`，由视图 `.task` 驱动状态收集，释放时关闭 Store。
@MainActor
@Observable
final class TagManagementViewModel {
    private let store: tags.TagManagementStore

    private(set) var state: tags.TagManagementState

    init(owner: account.AccountState? = nil) {
        let created = tags.IosTags.shared.createManagement(account: owner)
        self.store = created
        self.state = created.state.value
    }

    isolated deinit {
        store.close()
    }

    /// 持续收集共享状态流，随所属视图 `.task` 取消自动退订。
    func observe() async {
        await store.state.observe { state = $0 }
    }

    func requestRename(id: String) { store.requestRename(id: id) }
    func updateRenameInput(_ name: String) { store.updateName(name: name) }
    func requestDelete(id: String) { store.requestDelete(id: id) }
    func dismissDialog() { store.dismiss() }
    func confirmRename() { store.confirmRename() }
    func confirmDelete() { store.confirmDelete() }
    func retryRead() { store.retryRead() }
}

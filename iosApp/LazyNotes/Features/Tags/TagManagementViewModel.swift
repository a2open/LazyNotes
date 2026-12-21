import Foundation
import Observation
import LazyNotesShared

/// 标签管理页视图模型：通过 Swift Export 消费 `TagManagementStore.state`，退出时取消订阅并关闭 Store。
@MainActor
@Observable
final class TagManagementViewModel {
    private let store: tags.TagManagementStore
    private let observation = StoreObservation()

    private(set) var state: tags.TagManagementState

    init() {
        let created = tags.IosTags.shared.createManagement()
        self.store = created
        self.state = created.state.value
    }

    isolated deinit {
        observation.stop()
        store.close()
    }

    func startObserving() {
        observation.start(store.state) { [weak self] next in
            self?.state = next
        }
    }

    func stopObserving() { observation.stop() }

    func requestRename(id: String) { store.requestRename(id: id) }
    func updateName(_ name: String) { store.updateName(name: name) }
    func requestDelete(id: String) { store.requestDelete(id: id) }
    func dismiss() { store.dismiss() }
    func confirmRename() { store.confirmRename() }
    func confirmDelete() { store.confirmDelete() }
    func retryRead() { store.retryRead() }
}

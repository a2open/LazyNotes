import Foundation
import Observation
import LazyNotesShared

/// 组合检索页视图模型：独立持有 `SearchStore`，随页面销毁取消观察并关闭 Store。
@MainActor
@Observable
final class SearchViewModel {
    private let store: search.SearchStore
    private let observation = StoreObservation()

    private(set) var state: search.SearchState

    init(initialTagId: String?) {
        let created = search.IosSearch.shared.create(initialTagId: initialTagId)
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

    func updateKeyword(_ keyword: String) { store.updateKeyword(keyword: keyword) }
    func toggleTag(id: String) { store.toggleTag(id: id) }
    func toggleUntagged() { store.toggleUntagged() }
    func setDates(period: search.SearchPeriod, start: search.SearchDay?, end: search.SearchDay?) {
        store.setDates(period: period, start: start, end: end)
    }
    func reset() { store.reset() }
    func retryRead() { store.retryRead() }
    func refreshTime() { store.refreshTime() }
}

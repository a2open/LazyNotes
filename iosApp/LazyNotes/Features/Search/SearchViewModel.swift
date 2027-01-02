import Combine
import Foundation
import LazyNotesShared

/// 组合检索页视图模型：独立持有 `SearchStore`，由视图 `.task` 驱动状态收集，页面销毁时关闭 Store。
@MainActor
final class SearchViewModel: ObservableObject {
    private let store: SearchStore

    @Published private(set) var state: SearchState

    init(initialTagId: String?, container: AppContainer = AppContainer()) {
        let created = container.createSearchStore(initialTagId: initialTagId)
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

    func updateKeyword(_ keyword: String) { store.updateKeyword(keyword: keyword) }
    func toggleTag(id: String) { store.toggleTag(id: id) }
    func toggleUntagged() { store.toggleUntagged() }
    func updateDateFilter(period: SearchPeriod, start: SearchDay?, end: SearchDay?) {
        store.setDates(period: period, start: start, end: end)
    }
    func resetFilters() { store.reset() }
    func retryRead() { store.retryRead() }
    func refreshTime() { store.refreshTime() }
}

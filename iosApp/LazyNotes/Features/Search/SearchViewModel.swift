import Foundation
import Observation
import LazyNotesShared

/// 组合检索页视图模型：独立持有 `SearchStore`，由视图 `.task` 驱动状态收集，页面销毁时关闭 Store。
@MainActor
@Observable
final class SearchViewModel {
    private let store: search.SearchStore

    private(set) var state: search.SearchState

    init(initialTagId: String?, owner: account.AccountState? = nil) {
        let created = search.IosSearch.shared.create(initialTagId: initialTagId, account: owner)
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
    func updateDateFilter(period: search.SearchPeriod, start: search.SearchDay?, end: search.SearchDay?) {
        store.setDates(period: period, start: start, end: end)
    }
    func resetFilters() { store.reset() }
    func retryRead() { store.retryRead() }
    func refreshTime() { store.refreshTime() }
}

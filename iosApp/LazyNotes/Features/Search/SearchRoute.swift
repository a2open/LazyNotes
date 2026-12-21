import SwiftUI
import LazyNotesShared

/// 组合检索路由容器：首次显示时创建 [SearchViewModel]，响应前台恢复与系统时区变更以刷新本地日界。
struct SearchRoute: View {
    let initialTagId: String?
    let onSelectNote: (String) -> Void

    @State private var model: SearchViewModel?
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        if let model {
            SearchScreen(
                state: model.state,
                actions: SearchActions(
                    onUpdateKeyword: model.updateKeyword,
                    onSetDates: model.setDates,
                    onToggleTag: model.toggleTag,
                    onToggleUntagged: model.toggleUntagged,
                    onReset: model.reset,
                    onRetryRead: model.retryRead,
                    onSelectNote: onSelectNote
                )
            )
            .onAppear {
                model.startObserving()
                model.refreshTime()
            }
            .onDisappear { model.stopObserving() }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active {
                    model.startObserving()
                    model.refreshTime()
                } else if phase == .background {
                    model.stopObserving()
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .NSSystemTimeZoneDidChange)) { _ in
                model.refreshTime()
            }
        } else {
            Color.clear.onAppear {
                if model == nil { model = SearchViewModel(initialTagId: initialTagId) }
            }
        }
    }
}

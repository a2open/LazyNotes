import LazyNotesShared
import SwiftUI

/// 组合检索路由容器：首次显示时创建 [SearchViewModel]，响应前台恢复与系统时区变更以刷新本地日界，
/// 选中结果后通过窗口回传总线投递 [SelectedNoteResult]。
struct SearchRoute: View {
    /// 可选初始预选标签 ID；为 `nil` 时进入无预选条件的组合检索。
    let initialTagId: String?
    let onFinishToTimeline: () -> Void

    @Environment(\.navigationResultBus) private var resultBus
    @Environment(\.scenePhase) private var scenePhase

    @Environment(\.accountStore) private var accountStore

    var body: some View {
        ViewModelHost({
            SearchViewModel(initialTagId: initialTagId, owner: accountStore?.state.value)
        }) { model in
            SearchScreen(
                state: model.state,
                actions: SearchActions(
                    onUpdateKeyword: model.updateKeyword,
                    onUpdateDateFilter: model.updateDateFilter,
                    onToggleTag: model.toggleTag,
                    onToggleUntagged: model.toggleUntagged,
                    onResetFilters: model.resetFilters,
                    onRetryRead: model.retryRead,
                    onSelectNote: { noteId in
                        // 业务页面自行投递结果契约，导航容器仅负责通用退回根页动作。
                        resultBus?.send(SelectedNoteResult(noteId: noteId))
                        onFinishToTimeline()
                    }
                )
            )
            .task { await model.observe() }
            .onAppear { model.refreshTime() }
            .onChange(of: scenePhase) { phase in
                if phase == .active {
                    model.refreshTime()
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .NSSystemTimeZoneDidChange)) { _ in
                model.refreshTime()
            }
        }
    }
}

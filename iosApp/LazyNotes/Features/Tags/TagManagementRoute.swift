import SwiftUI
import LazyNotesShared

/// 标签管理路由容器：首次显示时创建 [TagManagementViewModel]，按页面和前后台状态控制观察生命周期。
struct TagManagementRoute: View {
    let onOpenTagSearch: (String) -> Void

    @State private var model: TagManagementViewModel?
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        if let model {
            TagManagementScreen(
                state: model.state,
                onSelectTag: onOpenTagSearch,
                onRequestRename: model.requestRename,
                onUpdateName: model.updateName,
                onRequestDelete: model.requestDelete,
                onDismissDialog: model.dismiss,
                onConfirmRename: model.confirmRename,
                onConfirmDelete: model.confirmDelete,
                onRetryRead: model.retryRead
            )
            .onAppear { model.startObserving() }
            .onDisappear { model.stopObserving() }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active {
                    model.startObserving()
                } else if phase == .background {
                    model.stopObserving()
                }
            }
        } else {
            Color.clear.onAppear {
                if model == nil { model = TagManagementViewModel() }
            }
        }
    }
}

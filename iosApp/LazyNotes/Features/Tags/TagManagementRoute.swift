import SwiftUI
import LazyNotesShared

/// 标签管理路由容器：首次显示时创建 [TagManagementViewModel]，按页面显隐控制观察生命周期。
struct TagManagementRoute: View {
    let onOpenTagSearch: (String) -> Void

    var body: some View {
        ViewModelHost(TagManagementViewModel.init) { model in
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
        }
    }
}

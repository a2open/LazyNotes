import SwiftUI
import LazyNotesShared

/// 标签管理路由容器：首次显示时创建 [TagManagementViewModel]，按页面显隐控制观察生命周期。
struct TagManagementRoute: View {
    let onOpenTagSearch: (String) -> Void

    @Environment(\.accountStore) private var accountStore

    var body: some View {
        ViewModelHost({ TagManagementViewModel(owner: accountStore?.state.value) }) { model in
            TagManagementScreen(
                state: model.state,
                onSelectTag: onOpenTagSearch,
                onRequestRename: model.requestRename,
                onUpdateRenameInput: model.updateRenameInput,
                onRequestDelete: model.requestDelete,
                onDismissDialog: model.dismissDialog,
                onConfirmRename: model.confirmRename,
                onConfirmDelete: model.confirmDelete,
                onRetryRead: model.retryRead
            )
            .task { await model.observe() }
        }
    }
}

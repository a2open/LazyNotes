import LazyNotesShared
import SwiftUI

/// 标签管理路由容器：首次显示时创建 [TagManagementViewModel]，按页面显隐控制观察生命周期。
struct TagManagementRoute: View {
    /// 点击标签行跳转到预选该标签 ID 的组合检索页回调。
    let onOpenTagSearch: (String) -> Void

    @Environment(\.appContainer) private var appContainer

    var body: some View {
        ViewModelHost({ TagManagementViewModel(container: appContainer) }) { model in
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

import SwiftUI

/// 游客时间线首页容器：持有 [TimelineViewModel] 并负责前台/时区生命周期，UI 渲染委托给 [TimelineScreen]。
struct TimelineRoute: View {
    // View 结构体可能反复初始化，首次显示时才为当前页面创建 KMP Store。
    @State private var model: TimelineViewModel?
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        if let model {
            timeline(model)
        } else {
            Color.clear.onAppear {
                if model == nil { model = TimelineViewModel() }
            }
        }
    }

    private func timeline(_ model: TimelineViewModel) -> some View {
        TimelineScreen(
            state: model.state,
            rows: model.rows,
            draft: model.draft,
            actions: TimelineActions(
                onRetrySave: model.retrySave,
                onSubmit: model.submit,
                onRequestEdit: model.requestEdit,
                onCancelEdit: model.cancelEdit,
                onRequestDelete: model.requestDelete,
                onConfirm: model.confirm,
                onDismiss: model.dismiss,
                onRetryRead: model.retryRead,
                onAcknowledgeScroll: model.acknowledgeScroll
            )
        )
        .onAppear {
            model.startObserving()
            model.refreshTime()
        }
        .onDisappear {
            model.stopObserving()
        }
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
    }
}

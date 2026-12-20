import SwiftUI

/// 游客时间线首页容器：持有 [TimelineModel] 并负责前台/时区生命周期，UI 渲染委托给 [TimelineContentView]。
struct TimelineView: View {
    // View 结构体可能反复初始化，首次显示时才为当前页面创建 KMP Store。
    @State private var model: TimelineModel?
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        if let model {
            timeline(model)
        } else {
            Color.clear.onAppear {
                if model == nil { model = TimelineModel() }
            }
        }
    }

    private func timeline(_ model: TimelineModel) -> some View {
        TimelineContentView(
            state: model.state,
            rows: model.rows,
            draft: model.draft,
            actions: TimelineActions(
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

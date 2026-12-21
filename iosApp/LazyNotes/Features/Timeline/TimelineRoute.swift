import SwiftUI
import LazyNotesShared

/// 游客时间线首页及应用根导航容器：持有 [TimelineViewModel] 与 `NavigationStack` 路径，页面切换不重建首页。
struct TimelineRoute: View {
    // View 结构体可能反复初始化，首次显示时才为当前页面创建 KMP Store。
    @State private var model: TimelineViewModel?
    @State private var path: [AppDestination] = []
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        if let model {
            NavigationStack(path: $path) {
                timeline(model)
                    .navigationDestination(for: AppDestination.self) { destination in
                        switch destination {
                        case .chatInfo:
                            ChatInfoScreen(
                                onOpenSearch: { path.append(.search(initialTagId: nil)) },
                                onOpenTagManagement: { path.append(.tagManagement) }
                            )
                        case .tagManagement:
                            TagManagementRoute(
                                onOpenTagSearch: { tagId in path.append(.search(initialTagId: tagId)) }
                            )
                        case .search(let initialTagId):
                            SearchRoute(
                                initialTagId: initialTagId,
                                onSelectNote: { noteId in
                                    // 先把目标 ID 交给首页 Store，再一键退回根页执行滚动与高亮。
                                    model.locateNote(id: noteId)
                                    path.removeAll()
                                }
                            )
                        }
                    }
            }
            .sheet(
                isPresented: Binding(
                    get: { model.editingTagNoteId != nil },
                    set: { presented in
                        if !presented { model.dismissTagEditor() }
                    }
                )
            ) {
                if let noteId = model.editingTagNoteId {
                    NoteTagEditorSheet(noteId: noteId) {
                        model.dismissTagEditor()
                    }
                    .presentationDetents([.medium, .large])
                }
            }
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
                onAcknowledgeScroll: model.acknowledgeScroll,
                onOpenSearch: { path.append(.search(initialTagId: nil)) },
                onOpenChatInfo: { path.append(.chatInfo) },
                onOpenTagSearch: { tagId in path.append(.search(initialTagId: tagId)) },
                onOpenTagEditor: model.openTagEditor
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

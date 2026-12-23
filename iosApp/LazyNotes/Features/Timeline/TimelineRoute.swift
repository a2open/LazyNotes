import SwiftUI
import LazyNotesShared

/// 首页持有时间线模型，离开页面时暂停观察并保留草稿。
struct TimelineRoute: View {
    let onOpenSearch: (String?) -> Void
    let onOpenChatInfo: () -> Void

    @Environment(\.navigationResultBus) private var resultBus	
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        ViewModelHost(TimelineViewModel.init) { model in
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
                    onOpenSearch: { onOpenSearch(nil) },
                    onOpenChatInfo: onOpenChatInfo,
                    onOpenTagSearch: { onOpenSearch($0) },
                    onOpenTagEditor: model.openTagEditor
                )
            )
            .onAppear {
                model.startObserving()
                model.refreshTime()
                if let result = resultBus?.consume(SelectedNoteResult.self) {
                    model.locateNote(id: result.noteId)
                }
            }
            .onDisappear {
                model.stopObserving()
            }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active {
                    model.refreshTime()
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .NSSystemTimeZoneDidChange)) { _ in
                model.refreshTime()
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
        }
    }

}

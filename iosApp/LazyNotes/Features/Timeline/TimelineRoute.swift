import SwiftUI
import LazyNotesShared

/// 首页持有时间线模型，离开页面时暂停观察并保留草稿。
struct TimelineRoute: View {
    let onOpenProfile: () -> Void
    let onOpenSearch: (String?) -> Void
    let onOpenChatInfo: () -> Void

    @Environment(\.accountStore) private var accountStore
    @Environment(\.navigationResultBus) private var resultBus
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        ViewModelHost({ TimelineViewModel(accountStore: accountStore) }) { model in
            TimelineScreen(
                state: model.state,
                rows: model.rows,
                draft: model.draft,
                title: model.accountState?.timelineTitle,
                avatarPath: model.accountState?.avatarUrl,
                actions: TimelineActions(
                    onRetrySave: model.retrySave,
                    onRetrySync: model.retrySync,
                    onSubmitNote: model.submitNote,
                    onRequestEdit: model.requestEdit,
                    onCancelEdit: model.cancelEdit,
                    onDeleteNote: model.deleteNote,
                    onConfirmDiscardDraft: model.confirmDiscardDraft,
                    onDismissDiscardConfirmation: model.dismissDiscardConfirmation,
                    onRetryRead: model.retryRead,
                    onAcknowledgeScroll: model.acknowledgeScroll,
                    onAcknowledgeEditFocus: model.acknowledgeEditFocus,
                    onOpenProfile: onOpenProfile,
                    onOpenSearch: { onOpenSearch(nil) },
                    onOpenChatInfo: onOpenChatInfo,
                    onOpenTagSearch: { onOpenSearch($0) },
                    onOpenTagEditor: model.openTagEditor
                )
            )
            .task {
                await model.observe()
            }
            .task {
                await model.observeAccount()
            }
            .onAppear {
                model.refreshTime()
                if let result = resultBus?.consume(SelectedNoteResult.self) {
                    model.locateNote(id: result.noteId)
                }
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
                    set: { if !$0 { model.dismissTagEditor() } }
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

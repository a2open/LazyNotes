import Combine
import Foundation
import LazyNotesShared

/// 单条笔记标签编辑模型：随编辑弹窗独立创建，由视图 `.task` 驱动状态收集，释放时关闭 Store。
@MainActor
final class NoteTagEditorViewModel: ObservableObject {
    private let store: NoteTagEditorStore

    @Published private(set) var state: NoteTagEditorState

    init(noteId: String, container: AppContainer = AppContainer()) {
        let created = container.createNoteTagEditorStore(noteId: noteId)
        self.store = created
        self.state = created.state.value
    }

    isolated deinit {
        store.close()
    }

    /// 持续收集共享状态流，随所属视图 `.task` 取消自动退订。
    func observe() async {
        await store.state.observe { state = $0 }
    }

    func toggleTag(id: String) { store.toggleTag(id: id) }
    func addNewTag(name: String) -> Bool { store.addTag(name: name) }
    func removeNewTag(name: String) { store.removeNewTag(name: name) }
    func save() { store.save() }
    func retryRead() { store.retryRead() }
}

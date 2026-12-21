import Foundation
import Observation
import LazyNotesShared

/// 单条笔记标签编辑模型，随编辑弹窗独立创建，关闭时取消观察并关闭 Store。
@MainActor
@Observable
final class NoteTagEditorViewModel {
    private let store: tags.NoteTagEditorStore
    private let observation = StoreObservation()

    private(set) var state: tags.NoteTagEditorState

    init(noteId: String) {
        let created = tags.IosTags.shared.createEditor(noteId: noteId)
        self.store = created
        self.state = created.state.value
    }

    isolated deinit {
        observation.stop()
        store.close()
    }

    func startObserving() {
        observation.start(store.state) { [weak self] next in
            self?.state = next
        }
    }

    func stopObserving() { observation.stop() }

    func toggleTag(id: String) { store.toggleTag(id: id) }
    func addTag(name: String) -> Bool { store.addTag(name: name) }
    func removeNewTag(name: String) { store.removeNewTag(name: name) }
    func save() { store.save() }
    func retryRead() { store.retryRead() }
}

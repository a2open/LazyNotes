/// 组合检索页选中的笔记结果契约，由调用方按自身意图消费。
struct SelectedNoteResult: Equatable {
    /// 选中笔记的稳定 ID。
    let noteId: String
}

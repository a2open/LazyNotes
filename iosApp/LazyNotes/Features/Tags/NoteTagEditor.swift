import LazyNotesShared
import SwiftUI

/// 单条笔记标签编辑容器：只需传入 [noteId]，首次显示时创建 [NoteTagEditorViewModel]，保存完成后自动关闭。
struct NoteTagEditorSheet: View {
    let noteId: String
    let onDismiss: () -> Void

    @Environment(\.accountStore) private var accountStore

    var body: some View {
        ViewModelHost({ NoteTagEditorViewModel(noteId: noteId, owner: accountStore?.state.value) })
        { model in
            NoteTagEditor(
                state: model.state,
                onToggleTag: model.toggleTag,
                onAddNewTag: model.addNewTag,
                onRemoveNewTag: model.removeNewTag,
                onSave: model.save,
                onRetryRead: model.retryRead,
                onDismiss: onDismiss
            )
            .task { await model.observe() }
            .interactiveDismissDisabled(model.state.writing)
            .onChange(of: model.state.saved) { saved in
                if saved { onDismiss() }
            }
        }
    }
}

/// 单条笔记标签编辑纯 UI 视图：独立管理输入焦点，支持多选已有标签、新建标签与失败重试。
struct NoteTagEditor: View {
    let state: NoteTagEditorState
    /// 切换指定 ID 已有标签选中态的回调。
    let onToggleTag: (String) -> Void
    /// 添加新标签名称回调；返回 `true` 时清空新标签输入框。
    let onAddNewTag: (String) -> Bool
    /// 移除指定名称待新建标签的回调。
    let onRemoveNewTag: (String) -> Void
    let onSave: () -> Void
    let onRetryRead: () -> Void
    let onDismiss: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var newTagName = ""

    private var canSave: Bool { canEdit && !state.tooManyTags }

    private var canEdit: Bool {
        !state.loading && !state.readFailed && !state.writing && state.error != .missingNote
    }

    var body: some View {
        VStack(spacing: 0) {
            header
            Rectangle().fill(palette.divider).frame(height: 0.5)

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    NoteTagInputRow(
                        newTagName: $newTagName,
                        canEdit: canEdit,
                        onSubmit: submitNewTag
                    )
                    if !state.loading && !state.readFailed {
                        let hint = state.tooManyTags ? "，请移除多余标签" : ""
                        Text("已选标签 \(state.selectedTags.count)/\(state.tagLimit)\(hint)")
                            .font(.system(size: 13))
                            .foregroundStyle(state.tooManyTags ? palette.danger : palette.muted)
                    }
                    if let errorText = errorMessage(state.error) {
                        Text(errorText)
                            .font(.system(size: 13))
                            .foregroundStyle(palette.danger)
                    }
                    NoteTagSelectionSection(
                        state: state,
                        canEdit: canEdit,
                        onToggleTag: onToggleTag,
                        onRemoveNewTag: onRemoveNewTag,
                        onRetryRead: onRetryRead
                    )
                }
                .padding(16)
            }
        }
        .background(palette.surface.ignoresSafeArea())
    }

    private var header: some View {
        HStack {
            Button("取消", action: onDismiss)
                .font(.system(size: 15))
                .foregroundStyle(palette.muted)
                .disabled(state.writing)
            Spacer()
            Text("编辑标签")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(palette.ink)
            Spacer()
            Button(action: onSave) {
                if state.writing {
                    ProgressView().controlSize(.small).tint(palette.primary)
                } else {
                    Text("保存")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(canSave ? palette.primary : palette.muted)
                }
            }
            .disabled(!canSave)
        }
        .padding(.horizontal, 16)
        // 为多档位 Sheet 顶部系统拖拽条预留空间，避免标题与拖拽条贴近。
        .padding(.top, 24)
        .padding(.bottom, 14)
    }

    private func submitNewTag() {
        guard canEdit, newTagName.contains(where: { !$0.isWhitespace }) else { return }
        // 直接根据同步返回值清空，避免切换其他标签清除错误时误删正在编辑的文本。
        if onAddNewTag(newTagName) {
            newTagName = ""
        }
    }

    private func errorMessage(_ error: TagError?) -> String? {
        switch error {
        case .invalidName: "标签不能为空，也不能含空白、不可见字符或「#，。！？、,!?」"
        case .nameConflict: "已存在同名标签，请重新保存"
        case .countChanged: "标签状态已变化，请重新保存"
        case .missingTag: "部分标签已不存在，已自动移除"
        case .missingNote: "该笔记已不存在"
        case .writeFailed: "保存失败，请重试"
        case nil: nil
        }
    }
}

#Preview("标签编辑 · 浅色") {
    NoteTagEditor(
        state: TagPreviewFixtures.shared.editorPopulated(),
        onToggleTag: { _ in },
        onAddNewTag: { _ in true },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.light)
}

#Preview("标签编辑错误 · 深色") {
    NoteTagEditor(
        state: TagPreviewFixtures.shared.editorInvalidName(),
        onToggleTag: { _ in },
        onAddNewTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("标签超限 · 深色") {
    NoteTagEditor(
        state: TagPreviewFixtures.shared.editorOverLimit(),
        onToggleTag: { _ in },
        onAddNewTag: { _ in true },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("标签读取失败 · 浅色") {
    NoteTagEditor(
        state: TagPreviewFixtures.shared.editorReadFailed(),
        onToggleTag: { _ in },
        onAddNewTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.light)
}

#Preview("标签保存中 · 深色") {
    NoteTagEditor(
        state: TagPreviewFixtures.shared.editorWriting(),
        onToggleTag: { _ in },
        onAddNewTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("暂无可选标签 · 浅色") {
    NoteTagEditor(
        state: TagPreviewFixtures.shared.editorEmpty(),
        onToggleTag: { _ in },
        onAddNewTag: { _ in true },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.light)
}

#Preview("笔记已不存在 · 深色") {
    NoteTagEditor(
        state: TagPreviewFixtures.shared.editorMissingNote(),
        onToggleTag: { _ in },
        onAddNewTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

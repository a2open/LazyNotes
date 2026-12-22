import SwiftUI
import LazyNotesShared

/// 单条笔记标签编辑容器：只需传入 [noteId]，首次显示时创建 [NoteTagEditorViewModel]，保存完成后自动关闭。
struct NoteTagEditorSheet: View {
    let noteId: String
    let onDismiss: () -> Void

    @State private var model: NoteTagEditorViewModel?

    var body: some View {
        Group {
            if let model {
                NoteTagEditor(
                    state: model.state,
                    onToggleTag: model.toggleTag,
                    onAddTag: model.addTag,
                    onRemoveNewTag: model.removeNewTag,
                    onSave: model.save,
                    onRetryRead: model.retryRead,
                    onDismiss: onDismiss
                )
                .onAppear { model.startObserving() }
                .onDisappear { model.stopObserving() }
                .interactiveDismissDisabled(model.state.writing)
                .onChange(of: model.state.saved) { _, saved in
                    if saved { onDismiss() }
                }
            } else {
                Color.clear.onAppear {
                    if model == nil { model = NoteTagEditorViewModel(noteId: noteId) }
                }
            }
        }
    }
}

/// 单条笔记标签编辑纯 UI 视图：独立管理输入焦点，支持多选已有标签、新建标签与失败重试。
struct NoteTagEditor: View {
    let state: tags.NoteTagEditorState
    let onToggleTag: (String) -> Void
    let onAddTag: (String) -> Bool
    let onRemoveNewTag: (String) -> Void
    let onSave: () -> Void
    let onRetryRead: () -> Void
    let onDismiss: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var newTagName = ""

    private var canSave: Bool { canEdit && !state.tooManyTags }

    private var canEdit: Bool {
        !state.loading && !state.readFailed && !state.writing && state.error != .MissingNote
    }

    var body: some View {
        VStack(spacing: 0) {
            header
            Rectangle().fill(palette.divider).frame(height: 0.5)

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    inputRow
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
                    contentSection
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
        .padding(.vertical, 14)
    }

    private var inputRow: some View {
        let trimmedHasContent = newTagName.contains { !$0.isWhitespace }
        let addEnabled = canEdit && trimmedHasContent
        return HStack(spacing: 8) {
            TextField("输入新标签", text: $newTagName)
                .font(.system(size: 15))
                .foregroundStyle(palette.ink)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .fill(palette.background)
                )
                .disabled(!canEdit)
                .onSubmit { submitNewTag() }

            Button(action: submitNewTag) {
                Text("添加")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 14)
                    .frame(height: 40)
                    .background(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(palette.primary)
                    )
            }
            .disabled(!addEnabled)
            .opacity(addEnabled ? 1.0 : 0.4)
        }
    }

    private var contentSection: some View {
        StateLayout(
            state: state.viewState,
            fillsAvailableSpace: false
        ) {
            StateLoadingView()
                .padding(.vertical, 24)
        } failure: {
            HStack(spacing: 10) {
                Text("标签加载失败")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.danger)
                Button("重试", action: onRetryRead)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(palette.primary)
            }
            .padding(.vertical, 16)
        } content: {
            VStack(alignment: .leading, spacing: 14) {
                let selected = state.selectedTags
                let newTags = selected.filter { $0.id == nil }
                let selectedIds = Set(selected.compactMap { $0.id })

                if !newTags.isEmpty {
                    Text("待新建标签")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.muted)
                    FlowLayout(horizontalSpacing: 8, verticalSpacing: 8) {
                        ForEach(Array(newTags.enumerated()), id: \.offset) { _, tag in
                            chipButton(
                                label: "#\(tag.name) ×",
                                selected: true,
                                accessibilityLabel: "移除待新建标签 \(tag.name)"
                            ) {
                                onRemoveNewTag(tag.name)
                            }
                        }
                    }
                }

                Text("可选标签")
                    .font(.system(size: 13))
                    .foregroundStyle(palette.muted)

                let available = state.availableTags
                if available.isEmpty {
                    Text("暂无已有标签，可在上方直接输入添加")
                        .font(.system(size: 14))
                        .foregroundStyle(palette.muted)
                } else {
                    FlowLayout(horizontalSpacing: 8, verticalSpacing: 8) {
                        ForEach(available, id: \.id) { tag in
                            chipButton(label: "#\(tag.name)", selected: selectedIds.contains(tag.id)) {
                                onToggleTag(tag.id)
                            }
                        }
                    }
                }
            }
        }
    }

    private func chipButton(
        label: String,
        selected: Bool,
        accessibilityLabel: String? = nil,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 14))
                .foregroundStyle(selected ? palette.link : palette.ink)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(
                    RoundedRectangle(cornerRadius: 7, style: .continuous)
                        .fill(selected ? palette.chipBackground : palette.background)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 7, style: .continuous)
                        .stroke(selected ? palette.link : .clear, lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
        .disabled(!canEdit)
        .accessibilityLabel(accessibilityLabel ?? label)
        .accessibilityAddTraits(accessibilityLabel == nil && selected ? .isSelected : [])
    }

    private func submitNewTag() {
        guard canEdit, newTagName.contains(where: { !$0.isWhitespace }) else { return }
        // 直接根据同步返回值清空，避免切换其他标签清除错误时误删正在编辑的文本。
        if onAddTag(newTagName) {
            newTagName = ""
        }
    }

    private func errorMessage(_ error: tags.TagError?) -> String? {
        switch error {
        case .InvalidName: "标签不能为空，且不能包含空格、# 或标点符号"
        case .NameConflict: "已存在同名标签，请重新保存"
        case .CountChanged: "标签状态已变化，请重新保存"
        case .MissingTag: "部分标签已不存在，已自动移除"
        case .MissingNote: "该笔记已不存在"
        case .WriteFailed: "保存失败，请重试"
        case nil: nil
        }
    }
}

#Preview("标签编辑 · 浅色") {
    NoteTagEditor(
        state: tags.TagPreviewFixtures.shared.editorPopulated(),
        onToggleTag: { _ in },
        onAddTag: { _ in true },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.light)
}

#Preview("标签编辑错误 · 深色") {
    NoteTagEditor(
        state: tags.TagPreviewFixtures.shared.editorInvalidName(),
        onToggleTag: { _ in },
        onAddTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("标签超限 · 深色") {
    NoteTagEditor(
        state: tags.TagPreviewFixtures.shared.editorOverLimit(),
        onToggleTag: { _ in },
        onAddTag: { _ in true },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("标签读取失败 · 浅色") {
    NoteTagEditor(
        state: tags.TagPreviewFixtures.shared.editorReadFailed(),
        onToggleTag: { _ in },
        onAddTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.light)
}

#Preview("标签保存中 · 深色") {
    NoteTagEditor(
        state: tags.TagPreviewFixtures.shared.editorWriting(),
        onToggleTag: { _ in },
        onAddTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("暂无可选标签 · 浅色") {
    NoteTagEditor(
        state: tags.TagPreviewFixtures.shared.editorEmpty(),
        onToggleTag: { _ in },
        onAddTag: { _ in true },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.light)
}

#Preview("笔记已不存在 · 深色") {
    NoteTagEditor(
        state: tags.TagPreviewFixtures.shared.editorMissingNote(),
        onToggleTag: { _ in },
        onAddTag: { _ in false },
        onRemoveNewTag: { _ in },
        onSave: {},
        onRetryRead: {},
        onDismiss: {}
    )
    .preferredColorScheme(.dark)
}

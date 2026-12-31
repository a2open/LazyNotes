import LazyNotesShared
import SwiftUI

/// 单条笔记标签编辑中的新标签输入与添加行。
struct NoteTagInputRow: View {
    @Binding var newTagName: String
    /// 当前是否允许输入与添加新标签。
    let canEdit: Bool
    /// 点击「添加」按钮或键盘提交时的回调。
    let onSubmit: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        let trimmedHasContent = newTagName.contains { !$0.isWhitespace }
        let addEnabled = canEdit && trimmedHasContent
        HStack(spacing: 8) {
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
                .onSubmit(onSubmit)

            Button(action: onSubmit) {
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
}

/// 单条笔记标签编辑中的待新建与可选标签列表区域（含加载与失败占位）。
struct NoteTagSelectionSection: View {
    let state: NoteTagEditorState
    /// 当前是否允许切换已有标签或移除待新建标签。
    let canEdit: Bool
    /// 切换指定 ID 已有标签选中态回调。
    let onToggleTag: (String) -> Void
    /// 移除指定名称待新建标签回调。
    let onRemoveNewTag: (String) -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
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
                            chipButton(
                                label: "#\(tag.name)",
                                selected: selectedIds.contains(tag.id)
                            ) {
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
}

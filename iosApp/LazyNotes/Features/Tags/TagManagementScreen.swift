import SwiftUI
import LazyNotesShared

/// 标签管理纯 UI 视图：展示标签与笔记数量、支持重名冲突保留与删除数量变化二次确认。
struct TagManagementScreen: View {
    let state: tags.TagManagementState
    let onSelectTag: (String) -> Void
    let onRequestRename: (String) -> Void
    let onUpdateName: (String) -> Void
    let onRequestDelete: (String) -> Void
    let onDismissDialog: () -> Void
    let onConfirmRename: () -> Void
    let onConfirmDelete: () -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var toast: ToastMessage?

    var body: some View {
        ZStack {
            VStack(spacing: 0) {
                if state.showReadErrorBanner {
                    ReadErrorBanner(onRetry: onRetryRead)
                }
                contentBody
            }
            .background(palette.background.ignoresSafeArea())
            .toast($toast)

            // 使用状态驱动弹层而非自动关闭的 `.alert`，确保重名冲突与数量变化时弹窗保留并展示反馈。
            if let dialog = state.dialog {
                switch dialog.kind {
                case .Rename: renameOverlay(dialog)
                case .Delete: deleteOverlay(dialog.tag)
                }
            }
        }
        .appNavigationBar(title: "标签管理")
        .onChange(of: state.error) { _, error in
            if error == .MissingTag {
                toast = ToastMessage(message: "标签已不存在")
            }
        }
    }

    private var contentBody: some View {
        let items = state.tags
        return StateLayout(
            state: state.viewState,
            onRetry: onRetryRead
        ) {
            StateEmptyView(
                title: "暂无标签",
                description: "发送时输入 #标签 即可创建"
            )
        } content: {
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.id) { index, tag in
                        tagRow(tag)
                        if index < items.count - 1 {
                            Rectangle()
                                .fill(palette.divider)
                                .frame(height: 0.5)
                                .padding(.leading, 16)
                        }
                    }
                }
                .background(palette.surface)
                .padding(.top, 12)
            }
        }
    }

    private func tagRow(_ tag: tags.TagItem) -> some View {
        HStack(spacing: 10) {
            Button { onSelectTag(tag.id) } label: {
                VStack(alignment: .leading, spacing: 3) {
                    Text("#\(tag.name)")
                        .font(.system(size: 16))
                        .foregroundStyle(palette.ink)
                        .multilineTextAlignment(.leading)
                    Text("\(tag.count) 条笔记")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.muted)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button("重命名") { onRequestRename(tag.id) }
                .font(.system(size: 14))
                .foregroundStyle(palette.link)
                .disabled(state.writing)

            Button("删除") { onRequestDelete(tag.id) }
                .font(.system(size: 14))
                .foregroundStyle(palette.danger)
                .disabled(state.writing)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 13)
    }

    private func renameOverlay(_ dialog: tags.TagManagementDialog) -> some View {
        let nameBinding = Binding<String>(
            get: { dialog.renameInput },
            set: { onUpdateName($0) }
        )
        return modalContainer(title: "重命名标签", onConfirm: onConfirmRename) {
            VStack(alignment: .leading, spacing: 10) {
                TextField("请输入新标签名", text: nameBinding)
                    .font(.system(size: 15))
                    .foregroundStyle(palette.ink)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(palette.background)
                    )
                    .disabled(state.writing)

                if let errorText = renameErrorMessage(state.error) {
                    Text(errorText)
                        .font(.system(size: 13))
                        .foregroundStyle(palette.danger)
                }
            }
        } confirmTitle: {
            "保存"
        } confirmColor: {
            palette.primary
        }
    }

    private func deleteOverlay(_ tag: tags.TagItem) -> some View {
        modalContainer(title: "删除标签", onConfirm: onConfirmDelete) {
            VStack(alignment: .leading, spacing: 8) {
                Text("移除 #\(tag.name)？将从 \(tag.count) 条笔记中移除该标签，所有关联笔记的正文均会保留。")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.ink)
                if state.error == .CountChanged {
                    Text("关联笔记数已更新为 \(tag.count) 条，请再次确认删除。")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.danger)
                } else if state.error == .WriteFailed {
                    Text("删除失败，请重试")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.danger)
                }
            }
        } confirmTitle: {
            "删除"
        } confirmColor: {
            palette.danger
        }
    }

    private func modalContainer<Content: View>(
        title: String,
        onConfirm: @escaping () -> Void,
        @ViewBuilder content: () -> Content,
        confirmTitle: () -> String,
        confirmColor: () -> Color
    ) -> some View {
        ZStack {
            Color.black.opacity(0.38)
                .ignoresSafeArea()
                .onTapGesture {
                    if !state.writing { onDismissDialog() }
                }

            VStack(alignment: .leading, spacing: 14) {
                Text(title)
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(palette.ink)

                if state.readFailed {
                    Button(state.loading ? "正在重新加载…" : "加载失败，点击重试", action: onRetryRead)
                        .foregroundStyle(palette.danger)
                        .disabled(state.loading)
                }
                content()

                HStack(spacing: 22) {
                    Spacer()
                    Button("取消", action: onDismissDialog)
                        .font(.system(size: 15))
                        .foregroundStyle(palette.muted)
                        .disabled(state.writing)
                    Button(confirmTitle(), action: onConfirm)
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(state.canConfirm ? confirmColor() : palette.muted)
                        .disabled(!state.canConfirm)
                }
                .padding(.top, 4)
            }
            .padding(20)
            .frame(maxWidth: 320)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(palette.surface)
            )
            .padding(.horizontal, 24)
        }
    }

    private func renameErrorMessage(_ error: tags.TagError?) -> String? {
        switch error {
        case .NameConflict: "已存在同名标签，请换一个名称"
        case .InvalidName: "标签不能为空，且不能包含空格、# 或标点符号"
        case .WriteFailed: "保存失败，请重试"
        default: nil
        }
    }
}

@MainActor
private func tagManagementPreview(_ state: tags.TagManagementState) -> some View {
    NavigationStack {
        TagManagementScreen(
            state: state,
            onSelectTag: { _ in },
            onRequestRename: { _ in },
            onUpdateName: { _ in },
            onRequestDelete: { _ in },
            onDismissDialog: {},
            onConfirmRename: {},
            onConfirmDelete: {},
            onRetryRead: {}
        )
    }
}

#Preview("标签管理 · 浅色") {
    tagManagementPreview(tags.TagPreviewFixtures.shared.managementPopulated())
        .preferredColorScheme(.light)
}

#Preview("标签管理 · 深色") {
    tagManagementPreview(tags.TagPreviewFixtures.shared.managementPopulated())
        .preferredColorScheme(.dark)
}

#Preview("标签管理空态 · 浅色") {
    tagManagementPreview(tags.TagPreviewFixtures.shared.managementEmpty())
        .preferredColorScheme(.light)
}

#Preview("重名冲突 · 浅色") {
    tagManagementPreview(tags.TagPreviewFixtures.shared.managementRenameConflict())
        .preferredColorScheme(.light)
}

#Preview("删除确认 · 深色") {
    tagManagementPreview(tags.TagPreviewFixtures.shared.managementDeleteConfirmation())
        .preferredColorScheme(.dark)
}

#Preview("读取失败 · 浅色") {
    tagManagementPreview(tags.TagPreviewFixtures.shared.managementReadFailed())
        .preferredColorScheme(.light)
}

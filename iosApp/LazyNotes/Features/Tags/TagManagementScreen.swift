import LazyNotesShared
import SwiftUI

/// 标签管理纯 UI 视图：展示标签与笔记数量、支持重名冲突保留与删除数量变化二次确认。
struct TagManagementScreen: View {
    let state: TagManagementState
    /// 点击标签行查看该标签下笔记的回调，参数为标签 ID。
    let onSelectTag: (String) -> Void
    /// 点击「重命名」打开重命名弹层的回调，参数为标签 ID。
    let onRequestRename: (String) -> Void
    let onUpdateRenameInput: (String) -> Void
    /// 点击「删除」发起删除确认的回调，参数为标签 ID。
    let onRequestDelete: (String) -> Void
    let onDismissDialog: () -> Void
    let onConfirmRename: () -> Void
    let onConfirmDelete: () -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var toast: ToastMessage?
    /// 系统关闭确认框时只更新展示状态，取消删除由取消按钮单独通知 Store。
    @State private var showingDelete = false

    var body: some View {
        VStack(spacing: 0) {
            if state.showReadErrorBanner {
                ReadErrorBanner(onRetry: onRetryRead)
            }
            contentBody
        }
        .background(palette.background.ignoresSafeArea())
        .toast($toast)
        .disabled(state.writing)
        .appNavigationBar(title: "标签管理")
        .navigationBarBackButtonHidden(state.writing && state.dialog?.kind == .delete)
        .modifier(
            TagRenameSheetModifier(
                draft: state.dialog?.kind == .rename ? state.dialog?.renameInput : nil,
                writing: state.writing,
                loading: state.loading,
                error: state.error,
                readFailed: state.readFailed,
                canConfirm: state.canConfirm,
                onUpdateRenameInput: onUpdateRenameInput,
                onCancel: onDismissDialog,
                onSave: onConfirmRename,
                onRetryRead: onRetryRead
            )
        )
        .modifier(
            TagDeleteAlertModifier(
                isPresented: $showingDelete,
                target: deleteTarget,
                countChanged: state.error == .countChanged,
                onCancel: onDismissDialog,
                onDelete: onConfirmDelete
            )
        )
        .onAppear { showingDelete = deleteTarget != nil }
        .onChange(of: deleteTarget) { target in
            // 只跟随 Store 的确认快照，关联数量变化后再次请求确认。
            showingDelete = target != nil
        }
        .onChange(of: state.error) { error in
            if error == .missingTag {
                toast = ToastMessage(message: "标签已不存在")
            } else if error == .writeFailed, state.dialog?.kind == .delete {
                // 删除确认框已由系统关闭，下次点击删除时重新获取关联数量。
                onDismissDialog()
                toast = ToastMessage(message: "删除失败，请重试")
            }
        }
    }

    private var deleteTarget: TagItem? {
        guard let dialog = state.dialog, dialog.kind == .delete,
            state.canConfirm, state.error != .writeFailed
        else { return nil }
        return dialog.tag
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

    private func tagRow(_ tag: TagItem) -> some View {
        HStack(spacing: 10) {
            Button {
                onSelectTag(tag.id)
            } label: {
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

            Button("删除") { onRequestDelete(tag.id) }
                .font(.system(size: 14))
                .foregroundStyle(palette.danger)
                .disabled(state.loading || state.readFailed)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 13)
    }
}

@MainActor
private func tagManagementPreview(_ state: TagManagementState) -> some View {
    NavigationStack {
        TagManagementScreen(
            state: state,
            onSelectTag: { _ in },
            onRequestRename: { _ in },
            onUpdateRenameInput: { _ in },
            onRequestDelete: { _ in },
            onDismissDialog: {},
            onConfirmRename: {},
            onConfirmDelete: {},
            onRetryRead: {}
        )
    }
}

#Preview("标签管理 · 浅色") {
    tagManagementPreview(TagPreviewFixtures.shared.managementPopulated())
        .preferredColorScheme(.light)
}

#Preview("标签管理 · 深色") {
    tagManagementPreview(TagPreviewFixtures.shared.managementPopulated())
        .preferredColorScheme(.dark)
}

#Preview("标签管理空态 · 浅色") {
    tagManagementPreview(TagPreviewFixtures.shared.managementEmpty())
        .preferredColorScheme(.light)
}

#Preview("重名冲突 · 浅色") {
    tagManagementPreview(TagPreviewFixtures.shared.managementRenameConflict())
        .preferredColorScheme(.light)
}

#Preview("删除确认 · 深色") {
    tagManagementPreview(TagPreviewFixtures.shared.managementDeleteConfirmation())
        .preferredColorScheme(.dark)
}

#Preview("读取失败 · 浅色") {
    tagManagementPreview(TagPreviewFixtures.shared.managementReadFailed())
        .preferredColorScheme(.light)
}

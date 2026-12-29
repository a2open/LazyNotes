import SwiftUI
import UIKit
import LazyNotesShared

/// 纯展示时间线视图：不依赖 [TimelineViewModel] 或数据库，便于 SwiftUI `#Preview` 直接注入虚构状态。
struct TimelineScreen: View {
    let state: TimelineState
    let rows: [NoteRow]
    let draft: TimelineDraft
    var title: String? = nil
    var avatarPath: String? = nil
    let actions: TimelineActions

    @Environment(\.timelineColors) private var palette
    @FocusState private var composerFocused: Bool

    @State private var menuTargetId: String?
    @State private var toast: ToastMessage?

    var body: some View {
        VStack(spacing: 0) {
            if state.showReadErrorBanner {
                ReadErrorBanner(onRetry: actions.onRetryRead)
            }

            timelineContent
                .toast($toast)

            TimelineDraftComposer(
                draft: draft,
                canFocusEdit: state.editingId != nil && state.confirmation == nil,
                onAcknowledge: actions.onAcknowledgeEditFocus,
                state: TimelineComposerState(
                    isEditing: state.editingId != nil,
                    canWrite: state.canWrite,
                    isInputFrozen: state.writing || state.confirmation != nil,
                    isDisabled: state.confirmation != nil
                ),
                isFocused: $composerFocused,
                onSubmit: actions.onSubmitNote,
                onCancelEdit: actions.onCancelEdit
            )
            .simultaneousGesture(TapGesture().onEnded { dismissMenu() })
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: title ?? ProfileStateKt.DEFAULT_TIMELINE_TITLE)
        .toolbar {
            ToolbarItemGroup(placement: .navigationBarTrailing) {
                Button {
                    dismissMenu()
                    actions.onOpenSearch()
                } label: {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(palette.ink)
                }
                .accessibilityLabel("搜索")

                Button {
                    dismissMenu()
                    actions.onOpenProfile()
                } label: {
                    Image(systemName: "ellipsis")
                        .foregroundStyle(palette.ink)
                }
                .accessibilityLabel("更多")
            }
        }
        .onChange(of: state.error) { error in
            switch error {
            case .writeFailed: toast = ToastMessage(message: "保存失败，请重试")
            case .missingNote: toast = ToastMessage(message: "笔记已不存在")
            // 读取失败时，横幅或失败页已提供重试入口。
            case .readFailed, nil: break
            }
        }
        .modifier(
            TimelineConfirmationDialogModifier(
                confirmation: state.confirmation,
                onConfirm: actions.onConfirmDiscardDraft,
                onDismiss: actions.onDismissDiscardConfirmation
            )
        )
    }

    private func dismissMenu() {
        if menuTargetId != nil {
            menuTargetId = nil
        }
    }

    private var timelineContent: some View {
        timelineBody
            .contentShape(Rectangle())
            .onTapGesture {
                dismissMenu()
                composerFocused = false
            }
            .overlayPreferenceValue(NoteBubbleAnchorKey.self) { anchors in
                if let targetId = menuTargetId,
                   let anchor = anchors[targetId],
                   let row = rows.first(where: { $0.id == targetId }), row.canShowMenu {
                    GeometryReader { proxy in
                        NoteBubbleMenu(
                            anchorFrame: proxy[anchor],
                            onCopy: {
                                UIPasteboard.general.string = row.body
                                dismissMenu()
                                toast = ToastMessage(message: "已复制")
                            },
                            failed: row.saveStatus == .failed,
                            canWrite: state.canWrite,
                            canEditTags: row.canEditTags,
                            onEditOrRetry: {
                                dismissMenu()
                                if row.saveStatus == .failed {
                                    actions.onRetrySave(row.id)
                                } else {
                                    actions.onRequestEdit(row.id)
                                }
                            },
                            onEditTags: {
                                dismissMenu()
                                actions.onOpenTagEditor(row.id)
                            },
                            onDelete: {
                                dismissMenu()
                                actions.onDeleteNote(row.id)
                            }
                        )
                    }
                }
            }
    }

    private var menuScrollHandler: (() -> Void)? {
        guard menuTargetId != nil else { return nil }
        return dismissMenu
    }

    private var timelineBody: some View {
        StateLayout(
            state: state.viewState,
            onRetry: actions.onRetryRead
        ) {
            StateEmptyView(
                title: "记录此刻的想法",
                description: "像给自己发消息一样，随手记下生活。"
            ) {
                Image(systemName: "text.bubble")
                    .font(.system(size: 40, weight: .light))
                    .foregroundStyle(palette.muted)
            }
        } content: {
            TimelineList(
                rows: rows,
                editingId: state.editingId,
                highlightedId: state.highlightedId,
                scrollRequest: state.readyScrollRequest,
                onRetrySave: state.canWrite ? actions.onRetrySave : nil,
                onRetrySync: actions.onRetrySync,
                onLongPress: { id in
                    menuTargetId = id
                },
                onTagClick: { tagId in
                    dismissMenu()
                    actions.onOpenTagSearch(tagId)
                },
                onScroll: menuScrollHandler,
                onAcknowledgeScroll: actions.onAcknowledgeScroll,
                avatarPath: avatarPath,
                onOpenProfile: {
                    dismissMenu()
                    actions.onOpenProfile()
                }
            )
        }
    }
}

// MARK: - SwiftUI Previews（复用共享层纯内存虚构状态，不打开真实数据库）

@MainActor
private func previewHost(_ state: TimelineState, draftText: String? = nil) -> some View {
    let rows = state.rows
    let text = draftText ?? rows.first { $0.id == state.editingId }?.body ?? ""
    return NavigationStack {
        TimelineScreen(state: state, rows: rows, draft: TimelineDraft(text), actions: TimelineActions())
    }
}

#Preview("空态 · 浅色") {
    previewHost(TimelinePreviewFixtures.shared.empty())
        .preferredColorScheme(.light)
}

#Preview("空态 · 深色") {
    previewHost(TimelinePreviewFixtures.shared.empty())
        .preferredColorScheme(.dark)
}

#Preview("时间线 · 浅色") {
    previewHost(TimelinePreviewFixtures.shared.populated())
        .preferredColorScheme(.light)
}

#Preview("时间线 · 深色") {
    previewHost(TimelinePreviewFixtures.shared.populated())
        .preferredColorScheme(.dark)
}

#Preview("定位高亮 · 浅色") {
    previewHost(TimelinePreviewFixtures.shared.highlighted())
        .preferredColorScheme(.light)
}

#Preview("编辑态 · 浅色") {
    previewHost(TimelinePreviewFixtures.shared.editing())
        .preferredColorScheme(.light)
}

#Preview("编辑态 · 深色") {
    previewHost(TimelinePreviewFixtures.shared.editing())
        .preferredColorScheme(.dark)
}

#Preview("读取失败") {
    previewHost(TimelinePreviewFixtures.shared.readFailed())
        .preferredColorScheme(.light)
}

#Preview("放弃草稿确认 · 深色") {
    previewHost(TimelinePreviewFixtures.shared.discardConfirmation(), draftText: "周末去骑车，记得带相机")
        .preferredColorScheme(.dark)
}

/// 仅输入区订阅草稿，逐字输入不会使时间线列表失效。
private struct TimelineDraftComposer: View {
    @ObservedObject var draft: TimelineDraft
    let canFocusEdit: Bool
    let onAcknowledge: () -> Void
    let state: TimelineComposerState
    let isFocused: FocusState<Bool>.Binding
    let onSubmit: () -> Void
    let onCancelEdit: () -> Void

    var body: some View {
        TimelineComposer(
            state: state,
            text: $draft.text,
            feedback: draft.feedback(editing: state.isEditing),
            isFocused: isFocused,
            onSubmit: onSubmit,
            onCancelEdit: onCancelEdit
        )
        // 等待回填与确认框关闭两个条件均满足，再消费聚焦请求。
        .onChange(of: draft.editFocusRequested && canFocusEdit) { ready in
            guard ready else { return }
            onAcknowledge()
            isFocused.wrappedValue = true
        }
    }
}

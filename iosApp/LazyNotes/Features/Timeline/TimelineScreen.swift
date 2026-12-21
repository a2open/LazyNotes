import SwiftUI
import UIKit
import LazyNotesShared

/// 纯展示时间线视图：不依赖 [TimelineViewModel] 或数据库，便于 SwiftUI `#Preview` 直接注入虚构状态。
struct TimelineScreen: View {
    let state: timeline.TimelineState
    let rows: [timeline.NoteRow]
    let draft: TimelineDraft
    let actions: TimelineActions

    @Environment(\.timelineColors) private var palette
    @FocusState private var composerFocused: Bool

    @State private var menuTargetId: String?
    @State private var toast: ToastMessage?

    var body: some View {
        VStack(spacing: 0) {
            timelineTopBar(title: state.title)
                .onTapGesture { dismissMenu() }

            if state.error == .ReadFailed && !rows.isEmpty {
                readErrorBanner
            }

            timelineContent
                .toast($toast)

            TimelineComposer(
                state: TimelineComposerState(
                    isEditing: state.editingId != nil,
                    canWrite: state.canWrite,
                    isInputFrozen: state.writing || state.confirmation != nil,
                    isDisabled: state.confirmation != nil
                ),
                // 通过 Bindable 创建绑定不会在父视图 body 读取 draft.text，保持打字隔离。
                text: Bindable(draft).text,
                isFocused: $composerFocused,
                onSubmit: actions.onSubmit,
                onCancelEdit: actions.onCancelEdit
            )
            .simultaneousGesture(TapGesture().onEnded { dismissMenu() })
        }
        .background(palette.background.ignoresSafeArea())
        .onChange(of: state.error) { _, error in
            switch error {
            case .ReadFailed: toast = ToastMessage(message: "加载失败，点击重试")
            case .WriteFailed: toast = ToastMessage(message: "保存失败，请重试")
            case .MissingNote: toast = ToastMessage(message: "笔记已不存在")
            case nil: break
            }
        }
        .modifier(
            TimelineConfirmationDialogModifier(
                confirmation: state.confirmation,
                onConfirm: actions.onConfirm,
                onDismiss: actions.onDismiss
            )
        )
    }

    private func dismissMenu() {
        if menuTargetId != nil {
            menuTargetId = nil
        }
    }

    private func timelineTopBar(title: String) -> some View {
        VStack(spacing: 0) {
            Text(title)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(palette.ink)
                .frame(maxWidth: .infinity)
                .frame(height: 54)
            Rectangle()
                .fill(palette.divider)
                .frame(height: 0.5)
        }
        .background(palette.bar.ignoresSafeArea(edges: .top))
    }

    private var readErrorBanner: some View {
        VStack(spacing: 0) {
            Button(action: actions.onRetryRead) {
                Text("加载失败，点击重试")
                    .font(.system(size: 13))
                    .foregroundStyle(palette.danger)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .background(palette.surface)
            Rectangle()
                .fill(palette.divider)
                .frame(height: 0.5)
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
                            failed: row.saveStatus == .Failed,
                            canWrite: state.canWrite,
                            onEditOrRetry: {
                                dismissMenu()
                                if row.saveStatus == .Failed {
                                    actions.onRetrySave(row.id)
                                } else {
                                    actions.onRequestEdit(row.id)
                                }
                            },
                            onDelete: {
                                dismissMenu()
                                actions.onRequestDelete(row.id)
                            }
                        )
                    }
                }
            }
    }

    @ViewBuilder
    private var timelineBody: some View {
        if state.loading && rows.isEmpty {
            ProgressView()
                .tint(palette.primary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if state.error == .ReadFailed && rows.isEmpty {
            VStack(spacing: 12) {
                Text("加载失败，点击重试")
                    .font(.system(size: 15))
                    .foregroundStyle(palette.danger)
                Button("重试", action: actions.onRetryRead)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(palette.primary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if state.isEmpty {
            emptyTimelineState
        } else {
            TimelineList(
                rows: rows,
                editingId: state.editingId,
                scrollTargetId: state.scrollTargetId,
                scrollSequence: state.scrollRequest?.sequence ?? 0,
                onRetrySave: state.canWrite ? actions.onRetrySave : nil,
                onLongPress: { id in
                    menuTargetId = id
                },
                onScroll: dismissMenu,
                onAcknowledgeScroll: actions.onAcknowledgeScroll
            )
        }
    }

    private var emptyTimelineState: some View {
        VStack(spacing: 0) {
            Image(systemName: "text.bubble")
                .font(.system(size: 40, weight: .light))
                .foregroundStyle(palette.muted)
            Text("记录此刻的想法")
                .font(.system(size: 18, weight: .semibold))
                .foregroundStyle(palette.ink)
                .padding(.top, 14)
            Text("像给自己发消息一样，随手记下生活。")
                .font(.system(size: 14))
                .foregroundStyle(palette.muted)
                .multilineTextAlignment(.center)
                .padding(.top, 6)
        }
        .padding(.horizontal, 32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

// MARK: - SwiftUI Previews（复用共享层纯内存虚构状态，不打开真实数据库）

@MainActor
private func previewHost(_ state: timeline.TimelineState, draftText: String? = nil) -> some View {
    let rows = state.rows
    let text = draftText ?? rows.first { $0.id == state.editingId }?.body ?? ""
    return TimelineScreen(state: state, rows: rows, draft: TimelineDraft(text), actions: TimelineActions())
}

#Preview("空态 · 浅色") {
    previewHost(timeline.TimelinePreviewFixtures.shared.empty())
        .preferredColorScheme(.light)
}

#Preview("空态 · 深色") {
    previewHost(timeline.TimelinePreviewFixtures.shared.empty())
        .preferredColorScheme(.dark)
}

#Preview("时间线 · 浅色") {
    previewHost(timeline.TimelinePreviewFixtures.shared.populated())
        .preferredColorScheme(.light)
}

#Preview("时间线 · 深色") {
    previewHost(timeline.TimelinePreviewFixtures.shared.populated())
        .preferredColorScheme(.dark)
}

#Preview("编辑态 · 浅色") {
    previewHost(timeline.TimelinePreviewFixtures.shared.editing())
        .preferredColorScheme(.light)
}

#Preview("编辑态 · 深色") {
    previewHost(timeline.TimelinePreviewFixtures.shared.editing())
        .preferredColorScheme(.dark)
}

#Preview("读取失败") {
    previewHost(timeline.TimelinePreviewFixtures.shared.readFailed())
        .preferredColorScheme(.light)
}

#Preview("删除确认") {
    previewHost(timeline.TimelinePreviewFixtures.shared.deleteConfirmation())
        .preferredColorScheme(.light)
}

#Preview("放弃草稿确认 · 深色") {
    previewHost(timeline.TimelinePreviewFixtures.shared.discardConfirmation(), draftText: "周末去骑车，记得带相机")
        .preferredColorScheme(.dark)
}

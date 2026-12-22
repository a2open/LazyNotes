import SwiftUI
import LazyNotesShared

/// 检索结果区：区分加载、读错、零匹配与创建时间倒序结果列表。
struct SearchResultList: View {
    let state: search.SearchState
    let onSelectNote: (String) -> Void
    let onReset: () -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        let items = state.results
        VStack(spacing: 0) {
            if state.showReadErrorBanner {
                ReadErrorBanner(message: "搜索失败，当前显示上次结果，点击重试", onRetry: onRetryRead)
            }

            StateLayout(
                state: state.viewState,
                onRetry: onRetryRead
            ) {
                StateEmptyView(
                    description: "没有找到相关笔记",
                    actionLabel: "清除条件",
                    onAction: onReset
                )
            } content: {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 0) {
                        Text("\(items.count) 条笔记")
                            .font(.system(size: 13))
                            .foregroundStyle(palette.muted)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)

                        ForEach(Array(items.enumerated()), id: \.element.id) { index, result in
                            resultRow(result)
                            if index < items.count - 1 {
                                Rectangle()
                                    .fill(palette.divider)
                                    .frame(height: 0.5)
                                    .padding(.leading, 16)
                            }
                        }
                    }
                }
                .scrollDismissesKeyboard(.interactively)
            }
        }
    }

    private func resultRow(_ result: search.SearchResult) -> some View {
        let noteTags = result.tags
        return Button { onSelectNote(result.id) } label: {
            VStack(alignment: .leading, spacing: 6) {
                Text(result.body)
                    .font(.system(size: 15))
                    .foregroundStyle(palette.ink)
                    .lineSpacing(3)
                    .lineLimit(4)
                    .multilineTextAlignment(.leading)

                FlowLayout(horizontalSpacing: 8, verticalSpacing: 4) {
                    Text(NoteTimeFormatter.format(createdAtMs: result.createdAtMs))
                        .font(.system(size: 12))
                        .foregroundStyle(palette.muted)
                    ForEach(Array(noteTags.enumerated()), id: \.offset) { _, tag in
                        Text("#\(tag.name)")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(palette.link)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 13)
            .background(palette.surface)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!state.canSelectResult)
    }
}

#Preview("静默刷新 · 浅色") {
    SearchResultList(
        state: search.SearchPreviewFixtures.shared.refreshing(),
        onSelectNote: { _ in }, onReset: {}, onRetryRead: {}
    )
    .preferredColorScheme(.light)
}

#Preview("刷新失败 · 深色") {
    SearchResultList(
        state: search.SearchPreviewFixtures.shared.refreshFailed(),
        onSelectNote: { _ in }, onReset: {}, onRetryRead: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("检索结果 · 浅色") {
    SearchResultList(
        state: search.SearchPreviewFixtures.shared.populated(),
        onSelectNote: { _ in },
        onReset: {},
        onRetryRead: {}
    )
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("检索无结果 · 深色") {
    SearchResultList(
        state: search.SearchPreviewFixtures.shared.empty(),
        onSelectNote: { _ in },
        onReset: {},
        onRetryRead: {}
    )
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}

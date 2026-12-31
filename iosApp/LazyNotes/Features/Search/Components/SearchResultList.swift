import LazyNotesShared
import SwiftUI

/// 检索结果区：区分加载、读错、零匹配与创建时间倒序结果列表。
struct SearchResultList: View {
    let results: [SearchResult]
    let viewState: ViewState
    /// 已有上次结果但刷新失败时，是否展示顶部重试横幅。
    let showReadErrorBanner: Bool
    /// 是否允许点击检索结果跳回时间线定位。
    let canSelectResult: Bool
    /// 选中某条结果笔记时的回调，参数为笔记稳定 ID。
    let onSelectNote: (String) -> Void
    let onResetFilters: () -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        VStack(spacing: 0) {
            if showReadErrorBanner {
                ReadErrorBanner(message: "搜索失败，当前显示上次结果，点击重试", onRetry: onRetryRead)
            }

            StateLayout(
                state: viewState,
                onRetry: onRetryRead
            ) {
                StateEmptyView(
                    description: "没有找到相关笔记",
                    actionLabel: "清除条件",
                    onAction: onResetFilters
                )
            } content: {
                let list = ScrollView {
                    LazyVStack(alignment: .leading, spacing: 0) {
                        Text("\(results.count) 条笔记")
                            .font(.system(size: 13))
                            .foregroundStyle(palette.muted)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)

                        ForEach(results, id: \.id) { result in
                            SearchResultRow(result: result, onSelectNote: onSelectNote)
                                .disabled(!canSelectResult)
                            if result.id != results.last?.id {
                                Rectangle()
                                    .fill(palette.divider)
                                    .frame(height: 0.5)
                                    .padding(.leading, 16)
                            }
                        }
                    }
                }
                // 短列表也允许纵向拖动，开始滚动即结束输入，无需将键盘拖到底部。
                .scrollDismissesKeyboard(.immediately)
                if #available(iOS 16.4, *) {
                    list.scrollBounceBehavior(.always, axes: .vertical)
                } else {
                    list
                }
            }
        }
    }
}

private struct SearchResultRow: View {
    let result: SearchResult
    let onSelectNote: (String) -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        let noteTags = result.tags
        return Button {
            onSelectNote(result.id)
        } label: {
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
    }
}

@MainActor
private func previewSearchResultList(_ state: SearchState) -> some View {
    SearchResultList(
        results: state.results,
        viewState: state.viewState,
        showReadErrorBanner: state.showReadErrorBanner,
        canSelectResult: state.canSelectResult,
        onSelectNote: { _ in },
        onResetFilters: {},
        onRetryRead: {}
    )
}

#Preview("静默刷新 · 浅色") {
    previewSearchResultList(SearchPreviewFixtures.shared.refreshing())
        .preferredColorScheme(.light)
}

#Preview("刷新失败 · 深色") {
    previewSearchResultList(SearchPreviewFixtures.shared.refreshFailed())
        .preferredColorScheme(.dark)
}

#Preview("检索结果 · 浅色") {
    previewSearchResultList(SearchPreviewFixtures.shared.populated())
        .background(TimelineColors.standard.background)
        .preferredColorScheme(.light)
}

#Preview("检索无结果 · 深色") {
    previewSearchResultList(SearchPreviewFixtures.shared.empty())
        .background(TimelineColors.standard.background)
        .preferredColorScheme(.dark)
}

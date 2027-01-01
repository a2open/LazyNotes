import LazyNotesShared
import SwiftUI

/// 检索条件与结果定位事件。
struct SearchActions {
    var onUpdateKeyword: (String) -> Void = { _ in }
    /// 按预设、起始日、结束日的顺序传入，未选的日期为 `nil`。
    var onUpdateDateFilter: (SearchPeriod, SearchDay?, SearchDay?) -> Void = { _, _, _ in }
    /// 按标签 ID 切换选择，同时退出「未分类」。
    var onToggleTag: (String) -> Void = { _ in }
    /// 切换「未分类」时清空具名标签选择。
    var onToggleUntagged: () -> Void = {}
    /// 清空全部关键词、日期与标签筛选条件。
    var onResetFilters: () -> Void = {}
    /// 标签和结果共用此入口，只恢复失败的订阅。
    var onRetryRead: () -> Void = {}
    /// 用笔记 ID 回到时间线定位。
    var onSelectNote: (String) -> Void = { _ in }
}

/// 组合关键词、日期和标签检索笔记。
struct SearchScreen: View {
    let state: SearchState
    let actions: SearchActions

    @Environment(\.timelineColors) private var palette
    @FocusState private var keywordFocused: Bool
    @State private var resetVersion = 0

    var body: some View {
        GeometryReader { proxy in
            VStack(spacing: 0) {
                SearchFilterPanel(
                    maxHeight: proxy.size.height * 0.6,
                    onTapBackground: dismissKeyboard
                ) {
                    SearchKeywordField(
                        keyword: state.keyword,
                        isFocused: $keywordFocused,
                        onUpdateKeyword: actions.onUpdateKeyword
                    )
                    SearchDateFilters(
                        dates: state.dates,
                        invalidDates: state.invalidDates,
                        resetVersion: resetVersion,
                        onUpdateDateFilter: actions.onUpdateDateFilter
                    )
                    .simultaneousGesture(TapGesture().onEnded { dismissKeyboard() })
                    SearchTagFilters(
                        availableTags: state.availableTags,
                        selectedIds: Set(state.selectedIds),
                        untagged: state.untagged,
                        tagsFailed: state.tagsFailed,
                        onToggleTag: actions.onToggleTag,
                        onToggleUntagged: actions.onToggleUntagged,
                        onRetryRead: actions.onRetryRead
                    )
                    .simultaneousGesture(TapGesture().onEnded { dismissKeyboard() })
                }
                SearchResultList(
                    results: state.results,
                    viewState: state.viewState,
                    showReadErrorBanner: state.showReadErrorBanner,
                    canSelectResult: state.canSelectResult,
                    onSelectNote: actions.onSelectNote,
                    onResetFilters: handleReset,
                    onRetryRead: actions.onRetryRead
                )
                // 空态和失败态没有可滚动列表，也允许点击留白结束输入。
                .contentShape(Rectangle())
                .onTapGesture(perform: dismissKeyboard)
                .simultaneousGesture(
                    DragGesture()
                        .onChanged { _ in
                            if keywordFocused { dismissKeyboard() }
                        }
                )
            }
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "查看聊天记录")
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button("重置", action: handleReset)
                    .foregroundStyle(palette.link)
            }
        }
    }

    private func dismissKeyboard() {
        keywordFocused = false
    }

    private func handleReset() {
        dismissKeyboard()
        resetVersion += 1
        actions.onResetFilters()
    }
}

/// 筛选内容超过可用高度时独立滚动，为键盘上方的结果区留出空间。
private struct SearchFilterPanel<Content: View>: View {
    let maxHeight: CGFloat
    let onTapBackground: () -> Void
    @ViewBuilder let content: () -> Content

    @Environment(\.timelineColors) private var palette
    @State private var filterHeight: CGFloat = 0

    var body: some View {
        let panel = ScrollView {
            VStack(alignment: .leading, spacing: 10, content: content)
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background {
                    palette.background.onTapGesture(perform: onTapBackground)
                }
                .overlay(alignment: .bottom) {
                    Rectangle().fill(palette.divider).frame(height: 0.5)
                }
                .onGeometryChange(for: CGFloat.self) {
                    $0.size.height
                } action: {
                    filterHeight = $0
                }
        }
        .frame(height: filterHeight > 0 ? min(filterHeight, maxHeight) : maxHeight)
        if #available(iOS 16.4, *) {
            panel.scrollBounceBehavior(.basedOnSize)
        } else {
            panel
        }
    }
}

@MainActor
private func searchPreview(_ state: SearchState) -> some View {
    NavigationStack {
        SearchScreen(state: state, actions: SearchActions())
    }
}

#Preview("检索结果 · 浅色") {
    searchPreview(SearchPreviewFixtures.shared.populated())
        .preferredColorScheme(.light)
}

#Preview("检索结果 · 深色") {
    searchPreview(SearchPreviewFixtures.shared.populated())
        .preferredColorScheme(.dark)
}

#Preview("检索无结果 · 浅色") {
    searchPreview(SearchPreviewFixtures.shared.empty())
        .preferredColorScheme(.light)
}

#Preview("检索未分类 · 深色") {
    searchPreview(SearchPreviewFixtures.shared.untagged())
        .preferredColorScheme(.dark)
}

#Preview("检索日期无效 · 浅色") {
    searchPreview(SearchPreviewFixtures.shared.invalidDates())
        .preferredColorScheme(.light)
}

#Preview("检索读取失败 · 浅色") {
    searchPreview(SearchPreviewFixtures.shared.readFailed())
        .preferredColorScheme(.light)
}

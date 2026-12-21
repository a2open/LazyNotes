import SwiftUI
import LazyNotesShared

/// 组合检索页事件分组，由路由一次绑定，预览使用空操作。
struct SearchActions {
    var onUpdateKeyword: (String) -> Void = { _ in }
    var onSetDates: (search.SearchPeriod, search.SearchDay?, search.SearchDay?) -> Void = { _, _, _ in }
    var onToggleTag: (String) -> Void = { _ in }
    var onToggleUntagged: () -> Void = {}
    var onReset: () -> Void = {}
    var onRetryRead: () -> Void = {}
    var onSelectNote: (String) -> Void = { _ in }
}

/// 组合检索纯 UI 视图：承接 [SearchFilters] 与 [SearchResultList]，提供顶栏「重置」操作。
struct SearchScreen: View {
    let state: search.SearchState
    let actions: SearchActions

    @Environment(\.timelineColors) private var palette
    @State private var filterHeight: CGFloat = 0
    @State private var resetVersion = 0

    var body: some View {
        GeometryReader { proxy in
            VStack(spacing: 0) {
                ScrollView {
                    SearchFilters(
                        state: state,
                        resetVersion: resetVersion,
                        onUpdateKeyword: actions.onUpdateKeyword,
                        onSetDates: actions.onSetDates,
                        onToggleTag: actions.onToggleTag,
                        onToggleUntagged: actions.onToggleUntagged,
                        onRetryRead: actions.onRetryRead
                    )
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { filterHeight = $0 }
                }
                .scrollBounceBehavior(.basedOnSize)
                .frame(height: min(filterHeight > 0 ? filterHeight : proxy.size.height, proxy.size.height * 0.6))
                SearchResultList(
                    state: state,
                    onSelectNote: actions.onSelectNote,
                    onReset: handleReset,
                    onRetryRead: actions.onRetryRead
                )
            }
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "查看聊天记录")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button("重置", action: handleReset)
                    .foregroundStyle(palette.link)
            }
        }
    }

    private func handleReset() {
        resetVersion += 1
        actions.onReset()
    }
}

@MainActor
private func searchPreview(_ state: search.SearchState) -> some View {
    NavigationStack {
        SearchScreen(state: state, actions: SearchActions())
    }
}

#Preview("检索结果 · 浅色") {
    searchPreview(search.SearchPreviewFixtures.shared.populated())
        .preferredColorScheme(.light)
}

#Preview("检索结果 · 深色") {
    searchPreview(search.SearchPreviewFixtures.shared.populated())
        .preferredColorScheme(.dark)
}

#Preview("检索无结果 · 浅色") {
    searchPreview(search.SearchPreviewFixtures.shared.empty())
        .preferredColorScheme(.light)
}

#Preview("检索未分类 · 深色") {
    searchPreview(search.SearchPreviewFixtures.shared.untagged())
        .preferredColorScheme(.dark)
}

#Preview("检索日期无效 · 浅色") {
    searchPreview(search.SearchPreviewFixtures.shared.invalidDates())
        .preferredColorScheme(.light)
}

#Preview("检索读取失败 · 浅色") {
    searchPreview(search.SearchPreviewFixtures.shared.readFailed())
        .preferredColorScheme(.light)
}

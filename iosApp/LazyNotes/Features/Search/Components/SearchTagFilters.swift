import LazyNotesShared
import SwiftUI

/// 标签快捷筛选、读取重试与全部标签面板入口。
struct SearchTagFilters: View {
    /// 当前空间全部可选标签列表；为空时隐藏快捷横滑条与「全部标签」入口。
    let availableTags: [TagItem]
    /// 已选中的标签 ID 集合。
    let selectedIds: Set<String>
    /// 是否选中「未分类」筛选条件。
    let untagged: Bool
    /// 标签列表是否加载失败；为 `true` 时显示顶部重试条。
    let tagsFailed: Bool
    /// 切换指定 ID 标签选中态回调。
    let onToggleTag: (String) -> Void
    let onToggleUntagged: () -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var showAllTags = false

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if tagsFailed {
                Button(action: onRetryRead) {
                    HStack {
                        Text("标签加载失败，点击重试")
                            .font(.system(size: 13))
                            .foregroundStyle(palette.danger)
                        Spacer()
                        Text("重试")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(palette.primary)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(
                        RoundedRectangle(cornerRadius: 7, style: .continuous)
                            .fill(palette.surface)
                    )
                }
                .buttonStyle(.plain)
            }
            HStack {
                SearchFilterChip(label: "未分类", selected: untagged, action: onToggleUntagged)
                Spacer()
                if !availableTags.isEmpty {
                    Button("全部标签（已选 \(selectedIds.count)）") { showAllTags = true }
                        .font(.system(size: 14))
                        .foregroundStyle(palette.link)
                }
            }
            if !availableTags.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(spacing: 7) {
                        ForEach(availableTags, id: \.id) { tag in
                            SearchFilterChip(
                                label: "#\(tag.name)",
                                selected: selectedIds.contains(tag.id)
                            ) { onToggleTag(tag.id) }
                            .lineLimit(1)
                            .frame(maxWidth: 234)
                        }
                    }
                }
                .fixedSize(horizontal: false, vertical: true)
            }
        }
        .sheet(isPresented: $showAllTags) {
            SearchTagSheetContent(
                availableTags: availableTags,
                selectedIds: selectedIds,
                untagged: untagged,
                onToggleTag: onToggleTag,
                onToggleUntagged: onToggleUntagged
            )
            .presentationDetents([.medium, .large])
        }
    }
}

#Preview("标签多选 · 浅色") {
    let state = SearchPreviewFixtures.shared.populated()
    SearchTagFilters(
        availableTags: state.availableTags,
        selectedIds: Set(state.selectedIds),
        untagged: state.untagged,
        tagsFailed: false,
        onToggleTag: { _ in },
        onToggleUntagged: {},
        onRetryRead: {}
    )
    .preferredColorScheme(.light)
}

#Preview("标签读取失败 · 深色") {
    let state = SearchPreviewFixtures.shared.untagged()
    SearchTagFilters(
        availableTags: state.availableTags,
        selectedIds: Set(state.selectedIds),
        untagged: state.untagged,
        tagsFailed: true,
        onToggleTag: { _ in },
        onToggleUntagged: {},
        onRetryRead: {}
    )
    .preferredColorScheme(.dark)
}

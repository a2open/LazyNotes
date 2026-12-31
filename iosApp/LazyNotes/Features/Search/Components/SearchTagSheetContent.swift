import LazyNotesShared
import SwiftUI

/// 全部标签面板，选择立即生效，完成按钮仅关闭面板。
struct SearchTagSheetContent: View {
    let availableTags: [TagItem]
    /// 当前已选中的标签 ID 集合，用于渲染选中态与顶栏计数。
    let selectedIds: Set<String>
    /// 是否已选中「未分类」筛选条件。
    let untagged: Bool
    /// 切换指定 ID 标签选中态回调。
    let onToggleTag: (String) -> Void
    let onToggleUntagged: () -> Void

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                SearchFilterChip(label: "未分类", selected: untagged, action: onToggleUntagged)
                ForEach(availableTags, id: \.id) { tag in
                    SearchFilterChip(label: "#\(tag.name)", selected: selectedIds.contains(tag.id))
                    { onToggleTag(tag.id) }
                }
            }
            .navigationTitle("全部标签（已选 \(selectedIds.count)）")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { dismiss() }
                }
            }
        }
    }
}

#Preview("标签多选 · 浅色") {
    let state = SearchPreviewFixtures.shared.populated()
    SearchTagSheetContent(
        availableTags: state.availableTags,
        selectedIds: Set(state.selectedIds),
        untagged: state.untagged,
        onToggleTag: { _ in },
        onToggleUntagged: {}
    )
    .preferredColorScheme(.light)
}

#Preview("未分类 · 深色") {
    let state = SearchPreviewFixtures.shared.untagged()
    SearchTagSheetContent(
        availableTags: state.availableTags,
        selectedIds: Set(state.selectedIds),
        untagged: state.untagged,
        onToggleTag: { _ in },
        onToggleUntagged: {}
    )
    .preferredColorScheme(.dark)
}

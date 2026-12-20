import SwiftUI
import LazyNotesShared

/// 列表只接收展示与定位所需的数据，复用模型缓存的行。
struct TimelineListView: View {
    let rows: [timeline.NoteRow]
    let editingId: String?
    let scrollTargetId: String?
    let onLongPress: (String) -> Void
    let onScroll: () -> Void
    let onAcknowledgeScroll: (String) -> Void

    @State private var position = ScrollPosition(idType: String.self)

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(rows, id: \.id) { row in
                    NoteRowView(
                        row: row,
                        isEditing: row.id == editingId,
                        onLongPress: onLongPress
                    )
                }
            }
            .scrollTargetLayout()
            .padding(.horizontal, 13)
            .padding(.vertical, 10)
        }
        .scrollPosition($position)
        .scrollDismissesKeyboard(.interactively)
        .onScrollPhaseChange { _, phase in
            if phase.isScrolling { onScroll() }
        }
        // 等待查询包含目标行，即使一次删除和新增使行数保持不变。
        .onChange(of: availableScrollTarget, initial: true) { _, targetId in
            guard let targetId else { return }
            position.scrollTo(id: targetId, anchor: .bottom)
            // 回执表示已发出定位请求，避免后续查询刷新重复定位。
            onAcknowledgeScroll(targetId)
        }
    }

    private var availableScrollTarget: String? {
        guard let id = scrollTargetId, rows.contains(where: { $0.id == id }) else { return nil }
        return id
    }
}

#Preview("时间线列表 · 浅色") {
    let state = timeline.TimelinePreviewFixtures.shared.populated()
    TimelineListView(
        rows: state.rows,
        editingId: nil,
        scrollTargetId: nil,
        onLongPress: { _ in },
        onScroll: {},
        onAcknowledgeScroll: { _ in }
    )
    .background(TimelinePalette.standard.background)
    .preferredColorScheme(.light)
}

#Preview("定位末条笔记 · 深色") {
    let rows = timeline.TimelinePreviewFixtures.shared.populated().rows
    TimelineListView(
        rows: rows,
        editingId: nil,
        scrollTargetId: rows.last?.id,
        onLongPress: { _ in },
        onScroll: {},
        onAcknowledgeScroll: { _ in }
    )
    .frame(height: 140)
    .background(TimelinePalette.standard.background)
    .preferredColorScheme(.dark)
}

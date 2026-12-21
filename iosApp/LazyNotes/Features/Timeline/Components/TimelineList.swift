import SwiftUI
import LazyNotesShared

/// 列表只接收展示与定位所需的数据，复用模型缓存的行。
struct TimelineList: View {
    let rows: [timeline.NoteRow]
    let editingId: String?
    let scrollTargetId: String?
    var scrollSequence: Int64 = 0
    let onRetrySave: ((String) -> Void)?
    let onLongPress: (String) -> Void
    let onScroll: () -> Void
    let onAcknowledgeScroll: (Int64) -> Void

    @State private var position = ScrollPosition(idType: String.self)

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(rows, id: \.id) { row in
                    NoteRowItem(
                        row: row,
                        isEditing: row.id == editingId,
                        onRetrySave: onRetrySave,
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
        // 等待列表包含目标行，即使一次删除和新增使行数保持不变。
        .onChange(of: availableScrollTarget, initial: true) { _, sequence in
            guard let sequence, let targetId = scrollTargetId else { return }
            position.scrollTo(id: targetId, anchor: .bottom)
            // 回执表示已发出定位请求，避免后续查询刷新重复定位。
            onAcknowledgeScroll(sequence)
        }
    }

    private var availableScrollTarget: Int64? {
        guard let id = scrollTargetId, rows.contains(where: { $0.id == id }) else { return nil }
        return scrollSequence
    }
}

#Preview("时间线列表 · 浅色") {
    let state = timeline.TimelinePreviewFixtures.shared.populated()
    TimelineList(
        rows: state.rows,
        editingId: nil,
        scrollTargetId: nil,
        onRetrySave: { _ in },
        onLongPress: { _ in },
        onScroll: {},
        onAcknowledgeScroll: { _ in }
    )
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("定位末条笔记 · 深色") {
    let rows = timeline.TimelinePreviewFixtures.shared.populated().rows
    TimelineList(
        rows: rows,
        editingId: nil,
        scrollTargetId: rows.last?.id,
        onRetrySave: { _ in },
        onLongPress: { _ in },
        onScroll: {},
        onAcknowledgeScroll: { _ in }
    )
    .frame(height: 140)
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}

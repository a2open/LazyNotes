import SwiftUI
import LazyNotesShared

/// 列表只接收展示与定位所需的数据，复用模型缓存的行。
struct TimelineList: View {
    let rows: [timeline.NoteRow]
    let editingId: String?
    var highlightedId: String? = nil
    var scrollRequest: timeline.ScrollRequest? = nil
    let onRetrySave: ((String) -> Void)?
    let onLongPress: (String) -> Void
    var onTagClick: (String) -> Void = { _ in }
    let onScroll: () -> Void
    let onAcknowledgeScroll: (String) -> Void

    @State private var position = ScrollPosition(idType: String.self)

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(rows, id: \.id) { row in
                    NoteRowItem(
                        row: row,
                        isEditing: row.id == editingId,
                        isHighlighted: row.id == highlightedId,
                        onRetrySave: onRetrySave,
                        onLongPress: onLongPress,
                        onTagClick: onTagClick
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
        .onChange(of: availableScrollId, initial: true) { _, id in
            guard let request = scrollRequest, let id else { return }
            let anchor: UnitPoint = switch request.mode {
            case .Locate: .top
            case .Tail: .bottom
            }
            position.scrollTo(id: id, anchor: anchor)
            // 发起定位后直接回执清除请求；Locate 模式随即触发高亮。
            onAcknowledgeScroll(id)
        }
    }

    private var availableScrollId: String? {
        guard let request = scrollRequest, rows.contains(where: { $0.id == request.id }) else { return nil }
        return request.id
    }
}

#Preview("时间线列表 · 浅色") {
    let state = timeline.TimelinePreviewFixtures.shared.populated()
    TimelineList(
        rows: state.rows,
        editingId: nil,
        onRetrySave: { _ in },
        onLongPress: { _ in },
        onScroll: {},
        onAcknowledgeScroll: { _ in }
    )
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("定位高亮 · 深色") {
    let state = timeline.TimelinePreviewFixtures.shared.highlighted()
    TimelineList(
        rows: state.rows,
        editingId: nil,
        highlightedId: state.highlightedId,
        onRetrySave: { _ in },
        onLongPress: { _ in },
        onScroll: {},
        onAcknowledgeScroll: { _ in }
    )
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}

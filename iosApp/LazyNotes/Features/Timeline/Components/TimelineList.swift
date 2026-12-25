import SwiftUI
import LazyNotesShared

/// 列表只接收展示与定位所需的数据，复用模型缓存的行。
struct TimelineList: View {
    let rows: [timeline.NoteRow]
    let editingId: String?
    var highlightedId: String? = nil
    var scrollRequest: timeline.ScrollRequest? = nil
    let onRetrySave: ((String) -> Void)?
    var onRetrySync: () -> Void = {}
    let onLongPress: (String) -> Void
    var onTagClick: (String) -> Void = { _ in }
    let onScroll: () -> Void
    let onAcknowledgeScroll: (String) -> Void
    var avatarPath: String? = nil
    var onOpenProfile: () -> Void = {}

    @State private var position = ScrollPosition(idType: String.self)

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                // 最新笔记放在滚动起点，键盘改变高度时无需根据历史行的估算高度追赶末行。
                ForEach(rows.reversed(), id: \.id) { row in
                    NoteRowItem(
                        row: row,
                        isEditing: row.id == editingId,
                        isHighlighted: row.id == highlightedId,
                        onRetrySave: onRetrySave,
                        onRetrySync: onRetrySync,
                        onLongPress: onLongPress,
                        onTagClick: onTagClick,
                        avatarPath: avatarPath,
                        onAvatarClick: onOpenProfile
                    )
                    .scaleEffect(y: -1)
                }
            }
            .scrollTargetLayout()
            .padding(.horizontal, 13)
            .padding(.vertical, 10)
        }
        .scrollPosition($position)
        // 列表随输入栏移动，避免系统在键盘动画期间再次补偿滚动偏移。
        .transaction { $0.scrollContentOffsetAdjustmentBehavior = .disabled }
        // 翻转列表和各行后，内容不足一屏时的底部对齐在视觉上对应顶部对齐。
        .defaultScrollAnchor(.bottom, for: .alignment)
        .scaleEffect(y: -1)
        .scrollDismissesKeyboard(.interactively)
        .onScrollPhaseChange { _, phase in
            if phase.isScrolling { onScroll() }
        }
        .onChange(of: availableScrollId, initial: true) { _, id in
            guard let request = scrollRequest, let id else { return }
            // 翻转后，搜索结果的视觉顶部对应 .bottom，列表起点对应最新笔记。
            switch request.mode {
            case .Locate: position.scrollTo(id: id, anchor: .bottom)
            case .Tail: position.scrollTo(edge: .top)
            }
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

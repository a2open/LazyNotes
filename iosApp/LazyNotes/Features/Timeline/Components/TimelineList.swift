import LazyNotesShared
import SwiftUI

/// 列表只接收展示与定位所需的数据，复用模型缓存的行。
struct TimelineList: View {
    /// 按创建时间升序排列的时间线笔记行列表（内部翻转使最新笔记靠近底部输入栏）。
    let rows: [NoteRow]
    /// 当前正在编辑的笔记稳定 ID；为 `nil` 时无编辑态高亮。
    let editingId: String?
    /// 当前检索定位高亮的笔记稳定 ID；为 `nil` 时无定位高亮。
    var highlightedId: String? = nil
    /// 待执行的滚动定位请求；为 `nil` 或目标不在当前列表中时不触发滚动。
    var scrollRequest: ScrollRequest? = nil
    /// 单条笔记保存失败时的点击重试回调；为 `nil` 时禁用重试按钮。
    let onRetrySave: ((String) -> Void)?
    var onRetrySync: () -> Void = {}
    /// 长按笔记气泡打开悬浮菜单的回调，参数为笔记稳定 ID。
    let onLongPress: (String) -> Void
    /// 点击气泡内已落库标签的回调，参数为标签 ID，默认空操作。
    var onTagClick: (String) -> Void = { _ in }
    /// 仅在气泡菜单打开时提供，避免平时跟踪每一帧的滚动偏移。
    let onScroll: (() -> Void)?
    /// 发起滚动定位后的回执回调，参数为已滚动定位的笔记稳定 ID。
    let onAcknowledgeScroll: (String) -> Void
    /// 气泡旁头像图片路径；为 `nil` 时展示默认人像占位图。
    var avatarPath: String? = nil
    var onOpenProfile: () -> Void = {}

    /// 长列表保持 nil，避免懒加载修正估算高度时反复触发视图更新。
    @State private var shortHeight: CGFloat?
    @Namespace private var scrollSpace

    var body: some View {
        GeometryReader { geometry in
            let viewport = geometry.size.height
            let target = availableScrollId
            ScrollViewReader { proxy in
                let list = ScrollView {
                    rowStack
                        .padding(.horizontal, 13)
                        .padding(.vertical, 10)
                        .background { menuScrollObserver }
                        .onGeometryChange(for: CGFloat?.self) { content in
                            content.size.height < viewport ? content.size.height : nil
                        } action: { height in
                            shortHeight = height
                        }
                }
                .coordinateSpace(name: scrollSpace)
                // 短列表按实际高度翻转并靠顶，长列表始终占满可用空间。
                .frame(height: min(shortHeight ?? viewport, viewport))
                .transaction { transaction in
                    // 新系统在键盘伸缩时避免重复补偿翻转列表的滚动偏移。
                    if #available(iOS 18.0, *) {
                        transaction.scrollContentOffsetAdjustmentBehavior = .disabled
                    }
                }
                .scaleEffect(y: -1)
                .scrollDismissesKeyboard(.interactively)
                .task(id: target) {
                    guard let request = scrollRequest, let id = target else { return }
                    // 等待首次布局注册目标行，离页或请求替换后不再回执。
                    await Task.yield()
                    guard !Task.isCancelled else { return }
                    proxy.scrollTo(id, anchor: request.mode == .locate ? .bottom : .top)
                    onAcknowledgeScroll(id)
                }

                if #available(iOS 18.0, *) {
                    list.withoutInvertedScrollEdgeEffect()
                        .onScrollPhaseChange { _, phase in
                            if phase.isScrolling { onScroll?() }
                        }
                } else {
                    list.simultaneousGesture(DragGesture().onChanged { _ in onScroll?() })
                }
            }
        }
    }

    // 辅助功能滚动或无动画跳转可能没有拖动手势或滚动阶段变化。
    // 只观察内容相对视口的位置，挂载时以当前偏移为基准，避免长按后菜单立即关闭。
    @ViewBuilder
    private var menuScrollObserver: some View {
        if let onScroll {
            GeometryReader { proxy in
                Color.clear.onChange(of: proxy.frame(in: .named(scrollSpace)).minY) { _ in
                    onScroll()
                }
            }
        }
    }

    private var rowStack: some View {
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
    }

    private var availableScrollId: String? {
        guard let request = scrollRequest, rows.contains(where: { $0.id == request.id }) else {
            return nil
        }
        return request.id
    }
}

private extension View {
    // 翻转后的滚动边缘效果可能覆盖整个长列表，使正文模糊且底部气泡无法长按。
    @ViewBuilder
    func withoutInvertedScrollEdgeEffect() -> some View {
        if #available(iOS 26.0, *) {
            scrollEdgeEffectHidden(true, for: .vertical)
        } else {
            self
        }
    }
}

#Preview("时间线列表 · 浅色") {
    let state = TimelinePreviewFixtures.shared.populated()
    TimelineList(
        rows: state.rows,
        editingId: nil,
        onRetrySave: { _ in },
        onLongPress: { _ in },
        onScroll: nil,
        onAcknowledgeScroll: { _ in }
    )
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("定位高亮 · 深色") {
    let state = TimelinePreviewFixtures.shared.highlighted()
    TimelineList(
        rows: state.rows,
        editingId: nil,
        highlightedId: state.highlightedId,
        onRetrySave: { _ in },
        onLongPress: { _ in },
        onScroll: nil,
        onAcknowledgeScroll: { _ in }
    )
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}

import LazyNotesShared
import SwiftUI

/// 长按气泡后弹出的深灰悬浮菜单（失败时将编辑替换为重试；已落库且标签齐全时提供标签入口），按真实测量尺寸锚定定位。
struct NoteBubbleMenu: View {
    /// 目标笔记气泡在容器坐标系中的边界框，用于就近锚定并在顶部空间不足时下翻。
    let anchorFrame: CGRect
    let onCopy: () -> Void
    /// 该条笔记是否处于保存失败态；为 `true` 时将「编辑」替换为「重试」并隐藏「标签」。
    var failed = false
    /// 当前空间是否允许写操作；为 `false` 时仅保留「复制」按钮。
    var canWrite = true
    /// 该条笔记是否允许打开标签编辑面板（需已落库且标签数据完整）。
    var canEditTags = false
    let onEditOrRetry: () -> Void
    var onEditTags: () -> Void = {}
    let onDelete: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        AnchoredMenuLayout(anchorFrame: anchorFrame) {
            HStack(spacing: 2) {
                menuButton("复制", systemImage: "doc.on.doc", action: onCopy)
                if canWrite {
                    menuButton(
                        failed ? "重试" : "编辑",
                        systemImage: failed ? "arrow.clockwise" : "square.and.pencil",
                        action: onEditOrRetry
                    )
                    if !failed && canEditTags {
                        menuButton("标签", systemImage: "tag", action: onEditTags)
                    }
                    menuButton("删除", systemImage: "trash", action: onDelete)
                }
            }
            .padding(.horizontal, 6)
            .padding(.vertical, 6)
            .background(
                RoundedRectangle(cornerRadius: 8, style: .continuous)
                    .fill(palette.menuBackground)
                    .shadow(color: .black.opacity(0.24), radius: 8, y: 3)
            )
        }
    }

    private func menuButton(
        _ title: String,
        systemImage: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Image(systemName: systemImage)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 17, height: 17)
                Text(title)
                    .font(.system(size: 12))
            }
            .foregroundStyle(palette.menuInk)
            .frame(minWidth: 62, minHeight: 46)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// 单次布局内读取菜单真实尺寸并做边界夹紧，上方空间不足时自动翻转至锚点下方。
private struct AnchoredMenuLayout: Layout {
    let anchorFrame: CGRect
    let gap: CGFloat = 10
    let edgeInset: CGFloat = 12

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        proposal.replacingUnspecifiedDimensions()
    }

    func placeSubviews(
        in bounds: CGRect,
        proposal: ProposedViewSize,
        subviews: Subviews,
        cache: inout ()
    ) {
        guard let menu = subviews.first else { return }
        let menuSize = menu.sizeThatFits(.unspecified)
        let anchor = anchorFrame.offsetBy(dx: bounds.minX, dy: bounds.minY)

        let minCenterY = bounds.minY + edgeInset + menuSize.height / 2
        let maxCenterY = max(minCenterY, bounds.maxY - edgeInset - menuSize.height / 2)
        let shouldShowBelow = (anchor.minY - menuSize.height - gap) < (bounds.minY + edgeInset)
        let preferredY =
            shouldShowBelow
            ? anchor.maxY + gap + menuSize.height / 2
            : anchor.minY - gap - menuSize.height / 2
        let centerY = min(max(preferredY, minCenterY), maxCenterY)

        let minCenterX = bounds.minX + edgeInset + menuSize.width / 2
        let maxCenterX = max(minCenterX, bounds.maxX - edgeInset - menuSize.width / 2)
        let centerX = min(max(anchor.midX, minCenterX), maxCenterX)

        menu.place(
            at: CGPoint(x: centerX, y: centerY),
            anchor: .center,
            proposal: ProposedViewSize(menuSize)
        )
    }
}

@MainActor
private func menuPreview(failed: Bool = false, canWrite: Bool = true) -> some View {
    let fixtures = TimelinePreviewFixtures.shared
    let row = failed ? fixtures.savingAndFailed().rows[0] : fixtures.populated().rows[1]
    return ZStack {
        TimelineColors.standard.background.ignoresSafeArea()
        NoteRowItem(
            row: row,
            isEditing: false,
            isHighlighted: false,
            onRetrySave: canWrite ? { _ in } : nil,
            onLongPress: { _ in },
            onTagClick: { _ in }
        )
        .padding(.horizontal, 13)
    }
    .overlayPreferenceValue(NoteBubbleAnchorKey.self) { anchors in
        if let anchor = anchors[row.id] {
            GeometryReader { proxy in
                NoteBubbleMenu(
                    anchorFrame: proxy[anchor],
                    onCopy: {},
                    failed: failed,
                    canWrite: canWrite,
                    canEditTags: !failed && row.canEditTags,
                    onEditOrRetry: {},
                    onEditTags: {},
                    onDelete: {}
                )
            }
        }
    }
}

#Preview("气泡与悬浮菜单 · 浅色") {
    menuPreview().preferredColorScheme(.light)
}

#Preview("气泡与悬浮菜单 · 深色") {
    menuPreview().preferredColorScheme(.dark)
}

#Preview("失败菜单 · 浅色") {
    menuPreview(failed: true).preferredColorScheme(.light)
}

#Preview("失败菜单 · 深色") {
    menuPreview(failed: true).preferredColorScheme(.dark)
}

#Preview("读取异常 · 仅复制") {
    menuPreview(failed: true, canWrite: false)
}

#Preview("顶部空间不足自动下翻") {
    ZStack {
        TimelineColors.standard.background.ignoresSafeArea()
        NoteBubbleMenu(
            anchorFrame: CGRect(x: 240, y: 20, width: 140, height: 42),
            onCopy: {},
            onEditOrRetry: {},
            onDelete: {}
        )
    }
    .preferredColorScheme(.light)
}

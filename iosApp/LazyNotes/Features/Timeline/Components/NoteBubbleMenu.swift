import SwiftUI
import LazyNotesShared

/// 长按气泡后弹出的深灰悬浮菜单（复制 / 编辑 / 删除），按真实测量尺寸锚定定位。
struct NoteBubbleMenu: View {
    let anchorFrame: CGRect
    let onCopy: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void

    @Environment(\.timelinePalette) private var palette

    var body: some View {
        AnchoredMenuLayout(anchorFrame: anchorFrame) {
            HStack(spacing: 2) {
                menuButton("复制", systemImage: "doc.on.doc", action: onCopy)
                menuButton("编辑", systemImage: "pencil", action: onEdit)
                menuButton("删除", systemImage: "trash", action: onDelete)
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

    private func menuButton(_ title: String, systemImage: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Image(systemName: systemImage)
                    .font(.system(size: 15, weight: .regular))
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

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard let menu = subviews.first else { return }
        let menuSize = menu.sizeThatFits(.unspecified)
        let anchor = anchorFrame.offsetBy(dx: bounds.minX, dy: bounds.minY)

        let minCenterY = bounds.minY + edgeInset + menuSize.height / 2
        let maxCenterY = max(minCenterY, bounds.maxY - edgeInset - menuSize.height / 2)
        let shouldShowBelow = (anchor.minY - menuSize.height - gap) < (bounds.minY + edgeInset)
        let preferredY = shouldShowBelow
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

#Preview("气泡与悬浮菜单 · 浅色") {
    let row = timeline.TimelinePreviewFixtures.shared.populated().rows[1]
    ZStack {
        TimelinePalette.standard.background.ignoresSafeArea()
        NoteRowView(row: row, isEditing: false) { _ in }
            .padding(.horizontal, 13)
        NoteBubbleMenu(
            anchorFrame: CGRect(x: 110, y: 390, width: 230, height: 42),
            onCopy: {},
            onEdit: {},
            onDelete: {}
        )
    }
    .preferredColorScheme(.light)
}

#Preview("气泡与悬浮菜单 · 深色") {
    let row = timeline.TimelinePreviewFixtures.shared.populated().rows[1]
    ZStack {
        TimelinePalette.standard.background.ignoresSafeArea()
        NoteRowView(row: row, isEditing: false) { _ in }
            .padding(.horizontal, 13)
        NoteBubbleMenu(
            anchorFrame: CGRect(x: 110, y: 390, width: 230, height: 42),
            onCopy: {},
            onEdit: {},
            onDelete: {}
        )
    }
    .preferredColorScheme(.dark)
}

#Preview("顶部空间不足自动下翻") {
    ZStack {
        TimelinePalette.standard.background.ignoresSafeArea()
        NoteBubbleMenu(
            anchorFrame: CGRect(x: 240, y: 20, width: 140, height: 42),
            onCopy: {},
            onEdit: {},
            onDelete: {}
        )
    }
    .preferredColorScheme(.light)
}

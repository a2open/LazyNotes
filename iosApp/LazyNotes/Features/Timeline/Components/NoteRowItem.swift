import SwiftUI
import LazyNotesShared

/// 向上传递各可见笔记气泡的布局锚点，仅在菜单打开时解析真实坐标，避免滚动期写入 `@State`。
struct NoteBubbleAnchorKey: PreferenceKey {
    static let defaultValue: [String: Anchor<CGRect>] = [:]

    static func reduce(value: inout [String: Anchor<CGRect>], nextValue: () -> [String: Anchor<CGRect>]) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
    }
}

/// 单条时间线记录视图（含可选居中时间头、右侧绿色气泡、可点击标签区、高亮框与默认方形圆角头像）。
struct NoteRowItem: View {
    let row: timeline.NoteRow
    let isEditing: Bool
    var isHighlighted: Bool = false
    let onRetrySave: ((String) -> Void)?
    let onLongPress: (String) -> Void
    var onTagClick: (String) -> Void = { _ in }

    @Environment(\.timelineColors) private var palette

    var body: some View {
        VStack(spacing: 0) {
            if let label = row.timeLabel {
                Text(label)
                    .font(.system(size: 12))
                    .foregroundStyle(palette.muted)
                    .frame(maxWidth: .infinity)
                    .padding(.top, 14)
                    .padding(.bottom, 8)
            }
            HStack(alignment: .top, spacing: 11) {
                Spacer(minLength: 0)
                // 保留同样的左侧空间，状态改变时长正文不会重新换行。
                HStack(alignment: .top, spacing: 4) {
                    saveIndicator
                    bubbleView
                }
                .frame(maxWidth: 338, alignment: .trailing)
                defaultAvatar
            }
            .padding(.vertical, 7)
        }
    }

    private var showHighlight: Bool { isEditing || isHighlighted }

    private var bubbleView: some View {
        let noteTags = row.tags
        return VStack(alignment: .leading, spacing: 6) {
            Text(row.body)
                .font(.system(size: 16))
                .lineSpacing(4)
                .foregroundStyle(palette.bubbleInk)

            if !noteTags.isEmpty {
                FlowLayout(horizontalSpacing: 6, verticalSpacing: 5) {
                    ForEach(Array(noteTags.enumerated()), id: \.offset) { _, tag in
                        bubbleTagChip(tag)
                    }
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(
            ZStack(alignment: .topTrailing) {
                RoundedRectangle(cornerRadius: 6, style: .continuous)
                    .fill(palette.bubble)
                BubbleTail()
                    .fill(palette.bubble)
                    .frame(width: 6, height: 10)
                    .offset(x: 5, y: 14)
            }
        )
        .padding(showHighlight ? 3 : 0)
        .overlay(
            RoundedRectangle(cornerRadius: 9, style: .continuous)
                .stroke(palette.highlight, lineWidth: 2.5)
                .opacity(showHighlight ? 1 : 0)
        )
        .animation(.easeInOut(duration: showHighlight ? 0.18 : 0.42), value: showHighlight)
        .contentShape(Rectangle())
        // 通过 Anchor 向上暴露气泡真实边界，避免硬编码坐标空间名。
        .anchorPreference(key: NoteBubbleAnchorKey.self, value: .bounds) { [row.id: $0] }
        .onLongPressGesture(minimumDuration: 0.45) {
            if row.canShowMenu { onLongPress(row.id) }
        }
        .accessibilityLabel("笔记气泡")
        .accessibilityValue(row.body)
        .accessibilityActions {
            if row.canShowMenu {
                Button("更多操作") { onLongPress(row.id) }
            }
        }
    }

    @ViewBuilder
    private func bubbleTagChip(_ tag: timeline.NoteTag) -> some View {
        let label = Text("#\(tag.name)")
            .font(.system(size: 13, weight: .medium))
            .foregroundStyle(palette.bubbleTag)
            .padding(.horizontal, 6)
            .padding(.vertical, 2)
            .background(
                RoundedRectangle(cornerRadius: 4, style: .continuous)
                    .fill(palette.bubbleTagBackground)
            )
        if let tagId = tag.id {
            Button { onTagClick(tagId) } label: { label }
                .buttonStyle(.plain)
                .accessibilityLabel("标签 \(tag.name)")
        } else {
            label
        }
    }

    @ViewBuilder
    private var saveIndicator: some View {
        if row.saveStatus == .Failed {
            Button { onRetrySave?(row.id) } label: {
                Image(systemName: "arrow.clockwise.circle.fill")
                    .font(.system(size: 21))
                    .foregroundStyle(palette.danger)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(onRetrySave == nil)
            .accessibilityLabel("保存失败，点击重试")
        } else if row.saveStatus == .Saving {
            ProgressView()
                .controlSize(.small)
                .frame(width: 44, height: 44)
                .accessibilityLabel("保存中")
        } else {
            Color.clear.frame(width: 44, height: 0)
        }
    }

    /// 统一默认方形圆角头像（v0.2 仍无点击跳转）。
    private var defaultAvatar: some View {
        RoundedRectangle(cornerRadius: 6, style: .continuous)
            .fill(palette.avatarBackground)
            .frame(width: 39, height: 39)
            .overlay(
                Image(systemName: "person.fill")
                    .font(.system(size: 20))
                    .foregroundStyle(palette.avatarInk)
            )
            .accessibilityHidden(true)
    }
}

private struct BubbleTail: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.move(to: CGPoint(x: rect.minX, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.midY))
        path.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
        path.closeSubpath()
        return path
    }
}

#Preview("带标签笔记 · 浅色") {
    let rows = timeline.TimelinePreviewFixtures.shared.populated().rows
    VStack {
        NoteRowItem(row: rows[0], isEditing: false, onRetrySave: nil, onLongPress: { _ in })
        NoteRowItem(row: rows[1], isEditing: false, onRetrySave: nil, onLongPress: { _ in })
    }
    .padding()
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("定位高亮 · 深色") {
    let row = timeline.TimelinePreviewFixtures.shared.highlighted().rows[1]
    NoteRowItem(row: row, isEditing: false, isHighlighted: true, onRetrySave: nil, onLongPress: { _ in })
        .padding()
        .background(TimelineColors.standard.background)
        .preferredColorScheme(.dark)
}

#Preview("保存失败与保存中 · 深色") {
    VStack {
        ForEach(timeline.TimelinePreviewFixtures.shared.savingAndFailed().rows, id: \.id) { row in
            NoteRowItem(row: row, isEditing: false, onRetrySave: { _ in }, onLongPress: { _ in })
        }
    }
    .padding()
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}

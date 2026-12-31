import LazyNotesShared
import SwiftUI

/// 单条时间线记录视图（含可选居中时间头、右侧绿色气泡、可点击标签区、高亮框与默认方形圆角头像）。
struct NoteRowItem: View {
    let row: NoteRow
    /// 该条笔记是否正处于编辑态（触发高亮描边）。
    let isEditing: Bool
    /// 该条笔记是否正处于检索定位高亮态（触发高亮描边），默认 `false`。
    var isHighlighted: Bool = false
    /// 保存失败图标点击重试回调；为 `nil` 时禁用失败重试按钮。
    let onRetrySave: ((String) -> Void)?
    var onRetrySync: () -> Void = {}
    /// 长按气泡或辅助功能「更多操作」触发回调，参数为笔记稳定 ID。
    let onLongPress: (String) -> Void
    /// 点击已落库标签胶囊的回调，参数为标签 ID，默认空操作。
    var onTagClick: (String) -> Void = { _ in }
    /// 右侧头像图片路径；为 `nil` 时回退默认人像占位图。
    var avatarPath: String? = nil
    /// 点击右侧头像进入个人主页的回调（辅助标签「个人主页」），默认空操作。
    var onAvatarClick: () -> Void = {}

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
                    NoteRowInteraction(
                        row: row,
                        showHighlight: isEditing || isHighlighted,
                        onLongPress: onLongPress
                    ) {
                        bubbleView
                    }
                    .accessibilityLabel("笔记气泡")
                }
                .frame(maxWidth: 338, alignment: .trailing)
                Button(action: onAvatarClick) {
                    UserAvatar(avatarPath: avatarPath)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("个人主页")
            }
            .padding(.vertical, 7)
        }
    }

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
    }

    @ViewBuilder
    private func bubbleTagChip(_ tag: NoteTag) -> some View {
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
            Button {
                onTagClick(tagId)
            } label: {
                label
            }
            .buttonStyle(.plain)
            .accessibilityLabel("标签 \(tag.name)")
        } else {
            label
        }
    }

    @ViewBuilder
    private var saveIndicator: some View {
        if row.syncFailed {
            Button(action: onRetrySync) {
                Image(systemName: "exclamationmark.circle.fill")
                    .font(.system(size: 21))
                    .foregroundStyle(palette.danger)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("同步失败，点击重试")
        } else if row.saveStatus == .failed {
            Button {
                onRetrySave?(row.id)
            } label: {
                Image(systemName: "arrow.clockwise.circle.fill")
                    .font(.system(size: 21))
                    .foregroundStyle(palette.danger)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(onRetrySave == nil)
            .accessibilityLabel("保存失败，点击重试")
        } else if row.saveStatus == .saving {
            ProgressView()
                .controlSize(.small)
                .frame(width: 44, height: 44)
                .accessibilityLabel("保存中")
        } else {
            Color.clear.frame(width: 44, height: 0)
        }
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
    let rows = TimelinePreviewFixtures.shared.populated().rows
    VStack {
        NoteRowItem(row: rows[0], isEditing: false, onRetrySave: nil, onLongPress: { _ in })
        NoteRowItem(row: rows[1], isEditing: false, onRetrySave: nil, onLongPress: { _ in })
    }
    .padding()
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("定位高亮 · 深色") {
    let row = TimelinePreviewFixtures.shared.highlighted().rows[1]
    NoteRowItem(
        row: row,
        isEditing: false,
        isHighlighted: true,
        onRetrySave: nil,
        onLongPress: { _ in }
    )
    .padding()
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}

@MainActor
private var saveStatusPreview: some View {
    VStack {
        ForEach(TimelinePreviewFixtures.shared.savingAndFailed().rows, id: \.id) { row in
            NoteRowItem(row: row, isEditing: false, onRetrySave: { _ in }, onLongPress: { _ in })
        }
    }
    .padding()
    .background(TimelineColors.standard.background)
}

#Preview("保存与同步状态 · 浅色") { saveStatusPreview.preferredColorScheme(.light) }
#Preview("保存与同步状态 · 深色") { saveStatusPreview.preferredColorScheme(.dark) }

import LazyNotesShared
import SwiftUI

/// 笔记气泡与头像、重试按钮分别响应手势。
struct NoteRowItem: View {
    let row: NoteRow
    let isEditing: Bool
    /// 搜索定位的临时高亮，独立于编辑状态。
    var isHighlighted: Bool = false
    /// 为 `nil` 时禁用本地保存重试，不影响云端同步重试。
    let onRetrySave: ((String) -> Void)?
    var onRetrySync: () -> Void = {}
    /// 长按气泡或辅助功能「更多操作」触发回调，参数为笔记稳定 ID。
    let onLongPress: (String) -> Void
    /// 只回传已入库标签的 ID。
    var onTagClick: (String) -> Void = { _ in }
    /// 右侧头像图片路径；为 `nil` 时回退默认人像占位图。
    var avatarPath: String? = nil
    /// 头像的辅助标签为「个人主页」。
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

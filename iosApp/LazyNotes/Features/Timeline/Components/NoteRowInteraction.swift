import LazyNotesShared
import SwiftUI

/// 向上传递各可见笔记气泡的布局锚点，仅在菜单打开时解析真实坐标，避免滚动期写入 `@State`。
struct NoteBubbleAnchorKey: PreferenceKey {
    static let defaultValue: [String: Anchor<CGRect>] = [:]

    static func reduce(
        value: inout [String: Anchor<CGRect>],
        nextValue: () -> [String: Anchor<CGRect>]
    ) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
    }
}

/// 将高亮、菜单锚点与长按手势限定在样式提供的笔记内容上。
struct NoteRowInteraction<Content: View>: View {
    /// 对应笔记行数据，用于暴露锚点键、正文无障碍值及是否允许弹出长按菜单。
    let row: NoteRow
    let showHighlight: Bool
    /// 长按手势或辅助功能「更多操作」触发时的回调，参数为笔记稳定 ID。
    let onLongPress: (String) -> Void
    @ViewBuilder let content: () -> Content

    @Environment(\.timelineColors) private var palette

    var body: some View {
        content()
            .padding(showHighlight ? 3 : 0)
            .overlay(
                RoundedRectangle(cornerRadius: 9, style: .continuous)
                    .stroke(palette.highlight, lineWidth: 2.5)
                    .opacity(showHighlight ? 1 : 0)
            )
            .animation(.easeInOut(duration: showHighlight ? 0.18 : 0.42), value: showHighlight)
            .contentShape(Rectangle())
            // 通过 Anchor 向上暴露内容真实边界，避免硬编码坐标空间名。
            .anchorPreference(key: NoteBubbleAnchorKey.self, value: .bounds) { [row.id: $0] }
            .onLongPressGesture(minimumDuration: 0.45) {
                if row.canShowMenu { onLongPress(row.id) }
            }
            .accessibilityValue(row.body)
            .accessibilityActions {
                if row.canShowMenu {
                    Button("更多操作") { onLongPress(row.id) }
                }
            }
    }
}

private struct NoteRowInteractionPreview: View {
    var body: some View {
        let row = TimelinePreviewFixtures.shared.populated().rows[0]
        NoteRowInteraction(row: row, showHighlight: true, onLongPress: { _ in }) {
            Text(row.body).padding(12)
        }
        .padding()
    }
}

#Preview("编辑高亮 · 浅色") {
    NoteRowInteractionPreview().preferredColorScheme(.light)
}

#Preview("编辑高亮 · 深色") {
    NoteRowInteractionPreview().preferredColorScheme(.dark)
}

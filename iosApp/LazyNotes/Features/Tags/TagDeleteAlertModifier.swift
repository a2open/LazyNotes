import SwiftUI
import LazyNotesShared

/// 删除确认使用 Store 固定的标签快照，关联数量变化时再次确认。
struct TagDeleteAlertModifier: ViewModifier {
    @Binding var isPresented: Bool
    let target: tags.TagItem?
    let countChanged: Bool
    let onCancel: () -> Void
    let onDelete: () -> Void

    func body(content: Content) -> some View {
        content
            .alert("删除标签", isPresented: $isPresented, presenting: target) { _ in
                Button("取消", role: .cancel, action: onCancel)
                Button("删除", role: .destructive, action: onDelete)
            } message: { tag in
                let warning = countChanged ? "关联笔记数已变化，请再次确认。\n" : ""
                Text("\(warning)将从 \(tag.count) 条笔记中移除 #\(tag.name)，所有关联笔记的正文均会保留。")
            }
    }
}

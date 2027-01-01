import LazyNotesShared
import SwiftUI

/// 确认期间关联笔记数变化时，需按最新数量再次确认。
struct TagDeleteAlertModifier: ViewModifier {
    @Binding var isPresented: Bool
    /// 待删除标签的快照，为 `nil` 时隐藏弹窗内容。
    let target: TagItem?
    /// 在提示语前显示数量变化警告。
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

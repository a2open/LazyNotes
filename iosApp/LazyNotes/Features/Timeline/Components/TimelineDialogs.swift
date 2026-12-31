import LazyNotesShared
import SwiftUI

/// 切换编辑目标前确认放弃当前输入。
struct TimelineConfirmationDialogModifier: ViewModifier {
    /// 待确认的放弃草稿弹窗数据；为 `nil` 时不展示弹窗。
    let confirmation: Confirmation?
    /// 点击「继续编辑」放弃当前输入并切换编辑目标的回调。
    let onConfirm: () -> Void
    let onDismiss: () -> Void

    func body(content: Content) -> some View {
        content.alert(
            "提示",
            isPresented: Binding(
                get: { confirmation != nil },
                set: { presented in
                    // 取消按钮与系统关闭统一经此回调，避免重复触发 dismiss。
                    if !presented, confirmation != nil {
                        onDismiss()
                    }
                }
            )
        ) {
            Button("取消", role: .cancel) {}
            Button("继续编辑", action: onConfirm)
        } message: {
            Text("当前输入的内容将丢失，是否继续编辑？")
        }
    }
}

#Preview("放弃草稿 · 浅色") {
    TimelineColors.standard.background
        .ignoresSafeArea()
        .modifier(
            TimelineConfirmationDialogModifier(
                confirmation: TimelinePreviewFixtures.shared.discardConfirmation().confirmation,
                onConfirm: {},
                onDismiss: {}
            )
        )
        .preferredColorScheme(.light)
}

#Preview("放弃草稿 · 深色") {
    TimelineColors.standard.background
        .ignoresSafeArea()
        .modifier(
            TimelineConfirmationDialogModifier(
                confirmation: TimelinePreviewFixtures.shared.discardConfirmation().confirmation,
                onConfirm: {},
                onDismiss: {}
            )
        )
        .preferredColorScheme(.dark)
}

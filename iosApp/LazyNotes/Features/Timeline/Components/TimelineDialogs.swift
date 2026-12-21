import SwiftUI
import LazyNotesShared

/// 切换编辑目标前确认放弃当前输入。
struct TimelineConfirmationDialogModifier: ViewModifier {
    let confirmation: timeline.Confirmation?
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
                confirmation: timeline.TimelinePreviewFixtures.shared.discardConfirmation().confirmation,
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
                confirmation: timeline.TimelinePreviewFixtures.shared.discardConfirmation().confirmation,
                onConfirm: {},
                onDismiss: {}
            )
        )
        .preferredColorScheme(.dark)
}

import SwiftUI
import LazyNotesShared

/// 删除和放弃草稿共用确认框，确认状态由共享层维护。
struct TimelineConfirmationDialogModifier: ViewModifier {
    let confirmation: timeline.Confirmation?
    let onConfirm: () -> Void
    let onDismiss: () -> Void

    func body(content: Content) -> some View {
        let dialogContent = confirmation.map(ConfirmationDialogContent.init)
        content.alert(
            dialogContent?.title ?? "",
            isPresented: Binding(
                get: { confirmation != nil },
                set: { presented in
                    // 取消按钮与系统关闭统一经此回调，避免重复触发 dismiss。
                    if !presented, confirmation != nil {
                        onDismiss()
                    }
                }
            ),
            presenting: confirmation
        ) { confirmation in
            let details = ConfirmationDialogContent(confirmation)
            Button("取消", role: .cancel) {}
            Button(details.confirmTitle, role: details.confirmRole, action: onConfirm)
        } message: { confirmation in
            Text(ConfirmationDialogContent(confirmation).message)
        }
    }
}

/// 穷尽映射共享层确认类型，新增枚举值时由编译器提示补齐文案与按钮角色。
private struct ConfirmationDialogContent {
    let title: String
    let message: String
    let confirmTitle: String
    let confirmRole: ButtonRole?

    init(_ confirmation: timeline.Confirmation) {
        switch confirmation.kind {
        case .Delete:
            title = "删除笔记"
            message = "删除后无法恢复，确定要删除这条笔记吗？"
            confirmTitle = "删除"
            confirmRole = .destructive
        case .DiscardInput:
            title = "提示"
            message = "当前输入的内容将丢失，是否继续编辑？"
            confirmTitle = "继续编辑"
            confirmRole = nil
        }
    }
}

#Preview("删除确认 · 浅色") {
    TimelineColors.standard.background
        .ignoresSafeArea()
        .modifier(
            TimelineConfirmationDialogModifier(
                confirmation: timeline.TimelinePreviewFixtures.shared.deleteConfirmation().confirmation,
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

/// 页面事件由容器绑定，预览使用空操作。
struct TimelineActions {
    var onRetrySave: (String) -> Void = { _ in }
    var onSubmit: () -> Void = {}
    var onRequestEdit: (String) -> Void = { _ in }
    var onCancelEdit: () -> Void = {}
    var onRequestDelete: (String) -> Void = { _ in }
    var onConfirm: () -> Void = {}
    var onDismiss: () -> Void = {}
    var onRetryRead: () -> Void = {}
    var onAcknowledgeScroll: (String) -> Void = { _ in }
}

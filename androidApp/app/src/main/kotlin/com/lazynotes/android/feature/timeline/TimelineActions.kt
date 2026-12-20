package com.lazynotes.android.feature.timeline

/** 页面级动作由路由一次绑定，预览使用无副作用的默认操作。 */
internal class TimelineActions(
    val onRetrySave: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onRequestEdit: (String) -> Unit = {},
    val onCancelEdit: () -> Unit = {},
    val onRequestDelete: (String) -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onRetryRead: () -> Unit = {},
    val onAcknowledgeScroll: (String) -> Unit = {},
    val onCopyFullText: (String) -> Unit = {},
)

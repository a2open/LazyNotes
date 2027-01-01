package com.lazynotes.android.feature.timeline

/** 页面级动作由路由一次绑定，预览使用无副作用的默认操作。 */
internal class TimelineActions(
    /** 按笔记 ID 重试本地新建，不改动当前草稿。 */
    val onRetrySave: (String) -> Unit = {},
    /** 重试当前账号的云端同步，不重复新增笔记。 */
    val onRetrySync: () -> Unit = {},
    /** 提交当前输入框正文：新建模式直接发送，编辑模式保存修改。 */
    val onSubmitNote: () -> Unit = {},
    /** 按笔记 ID 切换编辑目标。重选当前笔记会直接回填原文。 */
    val onRequestEdit: (String) -> Unit = {},
    /** 退出编辑模式并清空输入框与关联错误。 */
    val onCancelEdit: () -> Unit = {},
    /** 直接删除指定笔记，未入库的失败气泡仅从页面移除。 */
    val onDeleteNote: (String) -> Unit = {},
    /** 确认放弃当前输入并切换编辑目标。 */
    val onConfirmDiscardDraft: () -> Unit = {},
    /** 保留当前草稿和编辑状态。 */
    val onDismissDiscardConfirmation: () -> Unit = {},
    val onRetryRead: () -> Unit = {},
    /** 列表发起定位后回传目标笔记 ID，搜索定位由此触发高亮。 */
    val onAcknowledgeScroll: (String) -> Unit = {},
    /** 将指定笔记的正文写入系统剪贴板（不含标签）。 */
    val onCopyFullText: (String) -> Unit = {},
    /** 点击气泡头像或顶栏更多按钮进入个人主页。 */
    val onOpenProfile: () -> Unit = {},
    /** 用已入库的标签 ID 打开预选该标签的检索页。 */
    val onOpenSearch: () -> Unit = {},
    /** 点击气泡下的标签 ID，进入预选该标签的组合检索页。 */
    val onOpenTagSearch: (String) -> Unit = {},
    /** 为指定 ID 的已保存笔记打开标签编辑面板。 */
    val onOpenTagEditor: (String) -> Unit = {},
)

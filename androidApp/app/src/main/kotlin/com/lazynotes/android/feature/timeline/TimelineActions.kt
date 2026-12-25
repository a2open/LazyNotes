package com.lazynotes.android.feature.timeline

/** 页面级动作由路由一次绑定，预览使用无副作用的默认操作。 */
internal class TimelineActions(
    /** 重试保存指定 ID 的新建失败笔记，不影响输入框草稿。 */
    val onRetrySave: (String) -> Unit = {},
    /** 重试当前账号的云端同步。 */
    val onRetrySync: () -> Unit = {},
    /** 提交当前输入框正文：新建模式直接发送，编辑模式保存修改。 */
    val onSubmitNote: () -> Unit = {},
    /** 请求编辑指定 ID 的笔记；已有未发送草稿时先触发放弃确认。 */
    val onRequestEdit: (String) -> Unit = {},
    /** 退出编辑模式并清空输入框与关联错误。 */
    val onCancelEdit: () -> Unit = {},
    /** 直接删除指定笔记，未入库的失败气泡仅从页面移除。 */
    val onDeleteNote: (String) -> Unit = {},
    /** 确认放弃当前输入并切换编辑目标。 */
    val onConfirmDiscardDraft: () -> Unit = {},
    /** 关闭当前待确认弹窗，不改动输入框草稿或编辑状态。 */
    val onDismissDiscardConfirmation: () -> Unit = {},
    /** 读取失败后重新订阅时间线。 */
    val onRetryRead: () -> Unit = {},
    /** 列表发起指定笔记的滚动定位后回执，清除请求并在定位既有笔记时触发高亮。 */
    val onAcknowledgeScroll: (String) -> Unit = {},
    /** 将指定笔记的正文写入系统剪贴板（不含标签）。 */
    val onCopyFullText: (String) -> Unit = {},
    /** 从顶栏左侧头像进入个人主页。 */
    val onOpenProfile: () -> Unit = {},
    /** 从顶栏打开无预选条件的组合检索页。 */
    val onOpenSearch: () -> Unit = {},
    /** 打开聊天信息页。 */
    val onOpenChatInfo: () -> Unit = {},
    /** 点击气泡下的标签 ID，进入预选该标签的组合检索页。 */
    val onOpenTagSearch: (String) -> Unit = {},
    /** 为指定 ID 的已保存笔记打开标签编辑面板。 */
    val onOpenTagEditor: (String) -> Unit = {},
)

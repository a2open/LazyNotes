/// 页面事件由容器绑定，预览使用空操作。
struct TimelineActions {
    /// 按笔记 ID 重试本地新建，不改动当前草稿。
    var onRetrySave: (String) -> Void = { _ in }
    /// 重试当前账号的云端同步，不重复新增笔记。
    var onRetrySync: () -> Void = {}
    /// 提交当前输入框正文：新建模式直接发送，编辑模式保存修改。
    var onSubmitNote: () -> Void = {}
    /// 按笔记 ID 切换编辑目标。重选当前笔记会直接回填原文。
    var onRequestEdit: (String) -> Void = { _ in }
    /// 退出编辑模式并清空输入框与关联错误。
    var onCancelEdit: () -> Void = {}
    /// 直接删除指定笔记，未入库的失败气泡仅从页面移除。
    var onDeleteNote: (String) -> Void = { _ in }
    /// 确认放弃当前输入并切换编辑目标。
    var onConfirmDiscardDraft: () -> Void = {}
    /// 保留当前草稿和编辑状态。
    var onDismissDiscardConfirmation: () -> Void = {}
    var onRetryRead: () -> Void = {}
    /// 列表发起定位后回传目标笔记 ID，搜索定位由此触发高亮。
    var onAcknowledgeScroll: (String) -> Void = { _ in }
    /// 点击气泡头像或顶栏更多按钮进入个人主页。
    var onOpenProfile: () -> Void = {}
    /// 从顶栏打开无预选条件的组合检索页。
    var onOpenSearch: () -> Void = {}
    /// 用已入库的标签 ID 打开预选该标签的检索页。
    var onOpenTagSearch: (String) -> Void = { _ in }
    /// 为指定 ID 的已保存笔记打开标签编辑面板。
    var onOpenTagEditor: (String) -> Void = { _ in }
}

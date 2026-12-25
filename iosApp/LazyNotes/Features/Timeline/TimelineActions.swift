/// 页面事件由容器绑定，预览使用空操作。
struct TimelineActions {
    /// 重试保存指定 ID 的新建失败笔记，不影响输入框草稿。
    var onRetrySave: (String) -> Void = { _ in }
    /// 重试当前账号的云端同步。
    var onRetrySync: () -> Void = {}
    /// 提交当前输入框正文：新建模式直接发送，编辑模式保存修改。
    var onSubmitNote: () -> Void = {}
    /// 请求编辑指定 ID 的笔记；已有未发送草稿时先触发放弃确认。
    var onRequestEdit: (String) -> Void = { _ in }
    /// 退出编辑模式并清空输入框与关联错误。
    var onCancelEdit: () -> Void = {}
    /// 直接删除指定笔记，未入库的失败气泡仅从页面移除。
    var onDeleteNote: (String) -> Void = { _ in }
    /// 确认放弃当前输入并切换编辑目标。
    var onConfirmDiscardDraft: () -> Void = {}
    /// 关闭当前待确认弹窗，不改动输入框草稿或编辑状态。
    var onDismissDiscardConfirmation: () -> Void = {}
    /// 读取失败后重新订阅时间线。
    var onRetryRead: () -> Void = {}
    /// 列表发起指定笔记的滚动定位后回执，清除请求并在定位既有笔记时触发高亮。
    var onAcknowledgeScroll: (String) -> Void = { _ in }
    /// 视图消费编辑回填触发的聚焦请求后回执，清除一次性标记。
    var onAcknowledgeEditFocus: () -> Void = {}
    /// 从顶栏左侧头像进入个人主页。
    var onOpenProfile: () -> Void = {}
    /// 从顶栏打开无预选条件的组合检索页。
    var onOpenSearch: () -> Void = {}
    /// 打开聊天信息页。
    var onOpenChatInfo: () -> Void = {}
    /// 点击气泡下的标签 ID，进入预选该标签的组合检索页。
    var onOpenTagSearch: (String) -> Void = { _ in }
    /// 为指定 ID 的已保存笔记打开标签编辑面板。
    var onOpenTagEditor: (String) -> Void = { _ in }
}

/// 个人主页纯展示回调集合，由路由绑定至导航与 ViewModel，预览使用默认空实现。
struct ProfileActions {
    /// 已登录态点击顶部身份行进入「个人信息」页。
    var onOpenProfileInfo: (() -> Void)? = nil
    /// 游客态「登录/注册」或会话失效态「重新登录」入口；未配置云环境时为空。
    var onOpenAuth: (() -> Void)? = nil
    /// 未接入同步时为空，隐藏手动同步入口。
    var onRequestManualSync: (() -> Void)? = nil
    /// 统计读取失败后重新订阅当前空间统计。
    var onRetryStats: () -> Void = {}
    /// 打开「设置」页（游客与已登录态均可见）。
    var onOpenSettings: () -> Void = {}
    /// 打开「查看聊天记录」组合检索页。
    var onOpenSearch: () -> Void = {}
    /// 打开「标签管理」页。
    var onOpenTagManagement: () -> Void = {}
    /// 注销清理中断且用户选择「稍后处理」后的继续清理入口。
    var onRequestDeleteAccount: (() -> Void)? = nil
    /// 关闭注销清理续跑弹层。
    var onDismissDeleteAccountDialog: () -> Void = {}
    /// 发送或重发注销确认邮箱验证码。
    var onSendDeleteCode: () -> Void = {}
    /// 更新注销确认邮箱验证码输入。
    var onUpdateDeleteCode: (String) -> Void = { _ in }
    /// 确认永久注销或在清理中断后重试续跑。
    var onConfirmDeleteAccount: () -> Void = {}
}

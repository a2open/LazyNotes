/// 个人主页事件。未提供的可选操作隐藏对应入口。
struct ProfileActions {
    /// 仅已登录时可从身份行进入个人信息。
    var onOpenProfileInfo: (() -> Void)? = nil
    /// 游客登录注册与会话失效后的重新登录共用此入口。
    var onOpenAuth: (() -> Void)? = nil
    /// 触发当前账号的同步或重试。
    var onRequestManualSync: (() -> Void)? = nil
    /// 统计读取失败后重新订阅当前空间统计。
    var onRetryStats: () -> Void = {}
    /// 游客也可进入设置。
    var onOpenSettings: () -> Void = {}
    var onOpenSearch: () -> Void = {}
    var onOpenTagManagement: () -> Void = {}
    /// 选择「稍后处理」后，从主页继续未完成的注销清理。
    var onRequestDeleteAccount: (() -> Void)? = nil
    var onDismissDeleteAccountDialog: () -> Void = {}
    /// 发送或重发注销确认邮箱验证码。
    var onSendDeleteCode: () -> Void = {}
    var onUpdateDeleteCode: (String) -> Void = { _ in }
    /// 确认注销或重试未完成的清理。
    var onConfirmDeleteAccount: () -> Void = {}
}

/// 个人主页纯展示回调集合，由路由绑定至 ViewModel，预览使用默认空实现。
struct ProfileActions {
    /// 点击头像行触发更换头像。
    var onPickAvatar: () -> Void = {}
    /// 点击昵称行打开昵称编辑弹层。
    var onOpenNicknameEditor: () -> Void = {}
    /// 更新昵称输入框内容。
    var onUpdateNicknameDraft: (String) -> Void = { _ in }
    /// 关闭昵称编辑弹层，不保存改动。
    var onDismissNicknameEditor: () -> Void = {}
    /// 保存昵称修改；留空时恢复默认标题与称呼。
    var onSaveNickname: () -> Void = {}
    /// 未接入同步时为空，隐藏同步入口。
    var onRequestManualSync: (() -> Void)? = nil
    /// 统计读取失败后重新订阅当前空间统计。
    var onRetryStats: () -> Void = {}
    /// 点击「关于懒人笔记」打开关于弹窗。
    var onOpenAbout: () -> Void = {}
    /// 游客态或会话失效态入口：打开登录页。未配置云环境时为空。
    var onOpenLogin: (() -> Void)? = nil
    /// 游客态入口：打开注册新账号页。未配置云环境时为空。
    var onOpenRegister: (() -> Void)? = nil
    /// 已登录态入口：修改密码。
    var onOpenChangePassword: (() -> Void)? = nil
    /// 已登录态入口：退出登录。
    var onRequestSignOut: (() -> Void)? = nil
    /// 关闭退出登录弹窗。
    var onDismissSignOutDialog: () -> Void = {}
    /// 确认退出登录或重试本机凭据清理。
    var onConfirmSignOut: () -> Void = {}
    /// 已登录态入口：注销账号。
    var onRequestDeleteAccount: (() -> Void)? = nil
    /// 关闭注销账号弹层。
    var onDismissDeleteAccountDialog: () -> Void = {}
    /// 发送或重发注销确认邮箱验证码。
    var onSendDeleteCode: () -> Void = {}
    /// 更新注销确认邮箱验证码输入。
    var onUpdateDeleteCode: (String) -> Void = { _ in }
    /// 确认永久注销或在清理中断后重试续跑。
    var onConfirmDeleteAccount: () -> Void = {}
}

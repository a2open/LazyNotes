package com.lazynotes.android.feature.profile

/** 个人主页纯展示回调集合，由路由绑定至 ViewModel，预览使用默认空实现。 */
internal class ProfileActions(
    /** 返回首页时间线。 */
    val onBack: () -> Unit = {},
    /** 点击头像行触发更换头像。 */
    val onPickAvatar: () -> Unit = {},
    /** 点击昵称行打开昵称编辑弹窗。 */
    val onOpenNicknameEditor: () -> Unit = {},
    /** 更新昵称输入框内容。 */
    val onUpdateNicknameDraft: (String) -> Unit = {},
    /** 关闭昵称编辑弹窗，不保存改动。 */
    val onDismissNicknameEditor: () -> Unit = {},
    /** 保存昵称修改；留空时恢复默认标题与称呼。 */
    val onSaveNickname: () -> Unit = {},
    /** 未接入同步时为空，隐藏同步入口。 */
    val onRequestManualSync: (() -> Unit)? = null,
    /** 统计读取失败后重新订阅当前空间统计。 */
    val onRetryStats: () -> Unit = {},
    /** 清除一次性错误提示。 */
    val onDismissError: () -> Unit = {},
    /** 点击「关于懒人笔记」打开关于弹窗。 */
    val onOpenAbout: () -> Unit = {},
    /** 游客态或会话失效态入口：打开登录页。未配置云环境时为空。 */
    val onOpenLogin: (() -> Unit)? = null,
    /** 游客态入口：打开注册新账号页。未配置云环境时为空。 */
    val onOpenRegister: (() -> Unit)? = null,
    /** 已登录态入口：修改密码（由 02.5/后续联调接通）。 */
    val onOpenChangePassword: (() -> Unit)? = null,
    /** 已登录态入口：退出登录。 */
    val onRequestSignOut: (() -> Unit)? = null,
    /** 关闭退出登录弹窗。 */
    val onDismissSignOutDialog: () -> Unit = {},
    /** 确认退出登录或重试本机凭据清理。 */
    val onConfirmSignOut: () -> Unit = {},
    /** 已登录态入口：注销账号。 */
    val onRequestDeleteAccount: (() -> Unit)? = null,
    /** 关闭注销账号弹层。 */
    val onDismissDeleteAccountDialog: () -> Unit = {},
    /** 发送或重发注销确认邮箱验证码。 */
    val onSendDeleteCode: () -> Unit = {},
    /** 更新注销确认邮箱验证码输入。 */
    val onUpdateDeleteCode: (String) -> Unit = {},
    /** 确认永久注销或在清理中断后重试续跑。 */
    val onConfirmDeleteAccount: () -> Unit = {},
)

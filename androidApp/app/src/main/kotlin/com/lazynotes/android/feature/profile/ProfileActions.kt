package com.lazynotes.android.feature.profile

/** 个人主页纯展示回调集合，由路由绑定至导航与 ViewModel，预览使用默认空实现。 */
internal class ProfileActions(
    /** 返回首页时间线。 */
    val onBack: () -> Unit = {},
    /** 已登录态点击顶部身份行进入「个人信息」页。 */
    val onOpenProfileInfo: (() -> Unit)? = null,
    /** 游客态「登录/注册」或会话失效态「重新登录」入口；未配置云环境时为空。 */
    val onOpenAuth: (() -> Unit)? = null,
    /** 未接入同步时为空，隐藏手动同步入口。 */
    val onRequestManualSync: (() -> Unit)? = null,
    /** 统计读取失败后重新订阅当前空间统计。 */
    val onRetryStats: () -> Unit = {},
    /** 打开「设置」页（游客与已登录态均可见）。 */
    val onOpenSettings: () -> Unit = {},
    /** 打开「查看聊天记录」组合检索页。 */
    val onOpenSearch: () -> Unit = {},
    /** 打开「标签管理」页。 */
    val onOpenTagManagement: () -> Unit = {},
    /** 注销清理中断且用户选择「稍后处理」后的继续清理入口。 */
    val onRequestDeleteAccount: (() -> Unit)? = null,
    /** 关闭注销清理续跑弹层。 */
    val onDismissDeleteAccountDialog: () -> Unit = {},
    /** 发送或重发注销确认邮箱验证码。 */
    val onSendDeleteCode: () -> Unit = {},
    /** 更新注销确认邮箱验证码输入。 */
    val onUpdateDeleteCode: (String) -> Unit = {},
    /** 确认注销或在清理中断后重试续跑。 */
    val onConfirmDeleteAccount: () -> Unit = {},
)

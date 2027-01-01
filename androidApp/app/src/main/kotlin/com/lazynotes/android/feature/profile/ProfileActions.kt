package com.lazynotes.android.feature.profile

/** 个人主页事件。未提供的可选操作隐藏对应入口。 */
internal class ProfileActions(
    val onBack: () -> Unit = {},
    /** 仅已登录时可从身份行进入个人信息。 */
    val onOpenProfileInfo: (() -> Unit)? = null,
    /** 游客登录注册与会话失效后的重新登录共用此入口。 */
    val onOpenAuth: (() -> Unit)? = null,
    /** 触发当前账号的同步或重试。 */
    val onRequestManualSync: (() -> Unit)? = null,
    /** 统计读取失败后重新订阅当前空间统计。 */
    val onRetryStats: () -> Unit = {},
    /** 游客也可进入设置。 */
    val onOpenSettings: () -> Unit = {},
    val onOpenSearch: () -> Unit = {},
    val onOpenTagManagement: () -> Unit = {},
    /** 选择「稍后处理」后，从主页继续未完成的注销清理。 */
    val onRequestDeleteAccount: (() -> Unit)? = null,
    val onDismissDeleteAccountDialog: () -> Unit = {},
    /** 发送或重发注销确认邮箱验证码。 */
    val onSendDeleteCode: () -> Unit = {},
    val onUpdateDeleteCode: (String) -> Unit = {},
    /** 确认注销或重试未完成的清理。 */
    val onConfirmDeleteAccount: () -> Unit = {},
)

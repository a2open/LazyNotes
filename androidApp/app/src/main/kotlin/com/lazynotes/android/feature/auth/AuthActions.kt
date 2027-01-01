package com.lazynotes.android.feature.auth

/** 登录与注册共用的表单事件。 */
internal class AuthActions(
    val onBack: () -> Unit = {},
    /** 切换模式时保留邮箱并清空密码。 */
    val onSwitchMode: () -> Unit = {},
    val onUpdateEmail: (String) -> Unit = {},
    val onUpdatePassword: (String) -> Unit = {},
    val onUpdateVerificationCode: (String) -> Unit = {},
    /** 首次发送和倒计时结束后的重发共用此入口。 */
    val onSendVerificationCode: () -> Unit = {},
    val onUpdateNickname: (String) -> Unit = {},
    val onPickAvatar: () -> Unit = {},
    /** 仅移除注册时预选的头像。 */
    val onClearAvatar: () -> Unit = {},
    /** 按当前模式提交登录或注册表单。 */
    val onSubmit: () -> Unit = {},
)

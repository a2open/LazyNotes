package com.lazynotes.android.feature.auth

/** 登录与注册页面纯展示回调集合，由路由绑定至 [AuthViewModel]，预览使用默认空实现。 */
internal class AuthActions(
    /** 返回上一页。 */
    val onBack: () -> Unit = {},
    /** 切换登录与注册模式。 */
    val onSwitchMode: () -> Unit = {},
    /** 更新邮箱输入。 */
    val onUpdateEmail: (String) -> Unit = {},
    /** 更新密码输入。 */
    val onUpdatePassword: (String) -> Unit = {},
    /** 更新邮箱验证码输入。 */
    val onUpdateVerificationCode: (String) -> Unit = {},
    /** 请求发送或重发注册邮箱验证码。 */
    val onSendVerificationCode: () -> Unit = {},
    /** 更新注册可选昵称输入。 */
    val onUpdateNickname: (String) -> Unit = {},
    /** 选择或更换注册可选头像。 */
    val onPickAvatar: () -> Unit = {},
    /** 移除已选注册头像。 */
    val onClearAvatar: () -> Unit = {},
    /** 提交登录或注册表单。 */
    val onSubmit: () -> Unit = {},
)

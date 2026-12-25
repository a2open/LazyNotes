/// 登录与注册页面纯展示回调集合，由路由绑定至 `AuthViewModel`，预览使用默认空实现。
struct AuthActions {
    /// 切换登录与注册模式。
    var onSwitchMode: () -> Void = {}
    /// 更新邮箱输入。
    var onUpdateEmail: (String) -> Void = { _ in }
    /// 更新密码输入。
    var onUpdatePassword: (String) -> Void = { _ in }
    /// 更新邮箱验证码输入。
    var onUpdateVerificationCode: (String) -> Void = { _ in }
    /// 请求发送或重发注册邮箱验证码。
    var onSendVerificationCode: () -> Void = {}
    /// 更新注册可选昵称输入。
    var onUpdateNickname: (String) -> Void = { _ in }
    /// 选择或更换注册可选头像。
    var onPickAvatar: () -> Void = {}
    /// 移除已选注册头像。
    var onClearAvatar: () -> Void = {}
    /// 提交登录或注册表单。
    var onSubmit: () -> Void = {}
}

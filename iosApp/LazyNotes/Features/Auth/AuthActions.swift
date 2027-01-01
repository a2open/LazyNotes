/// 登录与注册共用的表单事件。
struct AuthActions {
    /// 切换模式时保留邮箱并清空密码。
    var onSwitchMode: () -> Void = {}
    var onUpdateEmail: (String) -> Void = { _ in }
    var onUpdatePassword: (String) -> Void = { _ in }
    var onUpdateVerificationCode: (String) -> Void = { _ in }
    /// 首次发送和倒计时结束后的重发共用此入口。
    var onSendVerificationCode: () -> Void = {}
    var onUpdateNickname: (String) -> Void = { _ in }
    var onPickAvatar: () -> Void = {}
    /// 仅移除注册时预选的头像。
    var onClearAvatar: () -> Void = {}
    /// 按当前模式提交登录或注册表单。
    var onSubmit: () -> Void = {}
}

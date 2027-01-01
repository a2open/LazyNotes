/** 邮箱登录和注册表单的操作，预览使用空回调。 */
export class AuthActions {
  onBack: () => void = () => {};
  /** 切换登录与注册时保留邮箱、清空密码。 */
  onSwitchMode: () => void = () => {};
  onUpdateEmail: (email: string) => void = () => {};
  onUpdatePassword: (password: string) => void = () => {};
  onUpdateVerificationCode: (code: string) => void = () => {};
  onUpdateNickname: (nickname: string) => void = () => {};
  onPickAvatar: () => void = () => {};
  /** 移除注册预选头像，不修改账号资料。 */
  onClearAvatar: () => void = () => {};
  onSendVerificationCode: () => void = () => {};
  /** 按当前模式提交，成功后由根导航响应会话变化。 */
  onSubmit: () => void = () => {};
}

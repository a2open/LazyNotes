import { AppContainer } from '../../core/state/AppContainer';
import { parseAuthFailureReason, parseAuthMode } from '../../core/generated/SharedEnums';
import { AvatarPicker } from '../../ui/image/AvatarCache';
import { AuthActions } from './AuthActions';
import { AuthScreen } from './AuthScreen';
import { AuthViewModel } from './AuthViewModel';

/** 从个人主页打开的登录与注册页。成功后根导航自动切换到账号时间线。 */
@ComponentV2
export struct AuthRoute {
  @Param container: AppContainer = AppContainer.guest();
  @Event onBack: () => void;
  private readonly model: AuthViewModel = new AuthViewModel(this.container);
  private readonly picker: AvatarPicker = new AvatarPicker();
  private readonly actions: AuthActions = {
    onBack: () => {
      if (!this.submitting) {
        this.onBack();
      }
    },
    onSwitchMode: () => this.model.switchMode(),
    onUpdateEmail: (email: string) => this.model.updateEmail(email),
    onUpdatePassword: (password: string) => this.model.updatePassword(password),
    onUpdateVerificationCode: (code: string) => this.model.updateVerificationCode(code),
    onUpdateNickname: (input: string) => this.model.updateNickname(input),
    onPickAvatar: () => {
      this.picker.pick(this.getUIContext(), (path: string) => this.model.replaceAvatar(path));
    },
    onClearAvatar: () => {
      this.picker.failed = false;
      this.model.clearAvatar();
    },
    onSendVerificationCode: () => this.model.sendVerificationCode(),
    onSubmit: () => {
      if (!this.picker.picking) {
        this.model.submit();
      }
    }
  };

  // 出栈无法取消应用级认证。两个返回入口都在事件触发时读取最新快照。
  private get submitting(): boolean {
    return this.model.state.submitting;
  }

  aboutToDisappear(): void {
    this.picker.cancel();
    this.model.close();
  }

  build() {
    NavDestination() {
      AuthScreen({
        title: this.model.state.title,
        mode: parseAuthMode(this.model.state.mode),
        email: this.model.state.email,
        password: this.model.state.password,
        verificationCode: this.model.state.verificationCode,
        nickname: this.model.state.nickname,
        nicknameTooLong: this.model.state.nicknameTooLong,
        avatarPath: this.model.state.avatarPath ?? undefined,
        avatarPickFailed: this.picker.failed,
        pickingAvatar: this.picker.picking,
        inputsEnabled: this.model.state.inputsEnabled,
        sendCodeLabel: this.model.state.sendCodeLabel,
        canSendCode: this.model.state.canSendCode,
        submitLabel: this.model.state.submitLabel,
        canSubmit: this.model.state.canSubmit && !this.picker.picking,
        submitting: this.model.state.submitting,
        error: parseAuthFailureReason(this.model.state.error),
        actions: this.actions
      })
    }
    .hideTitleBar(true)
    .onBackPressed(() => this.submitting)
    .onShown(() => this.model.startObserving())
    .onHidden(() => this.model.stopObserving())
  }
}

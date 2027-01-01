import { AuthFailureReason, AuthMode } from '../../core/generated/SharedEnums';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { AuthActions } from './AuthActions';
import { authFailureMessage } from './AuthFailureMessage';
import { AuthCredentialsSection, AuthOptionalProfileSection } from './components/AuthFormSections';

/** 邮箱登录和验证注册共用的页面，注册可直接完成，无需填写昵称和头像。 */
@ComponentV2
export struct AuthScreen {
  @Require @Param title: string;
  @Require @Param mode: AuthMode;
  @Require @Param email: string;
  @Require @Param password: string;
  @Param verificationCode: string = '';
  @Param nickname: string = '';
  @Param nicknameTooLong: boolean = false;
  /** 未选择时隐藏移除按钮。 */
  @Param avatarPath: string | undefined = undefined;
  /** 生成缩略图期间锁定切换与提交，避免迟到的结果被漏交。 */
  @Param pickingAvatar: boolean = false;
  @Param avatarPickFailed: boolean = false;
  /** 由共享层控制编辑权限，提交中不可修改。 */
  @Param inputsEnabled: boolean = true;
  /** 只在注册时显示，包含重发倒计时。 */
  @Param sendCodeLabel: string = '';
  @Param canSendCode: boolean = false;
  /** 含当前模式的提交进度文案。 */
  @Require @Param submitLabel: string;
  @Require @Param canSubmit: boolean;
  /** 登录或注册提交至访问核验结束前，禁止返回和切换模式。 */
  @Param submitting: boolean = false;
  /** 为空时不占用提示区域。 */
  @Param error: AuthFailureReason | null = null;
  @Param actions: AuthActions = new AuthActions();

  private clearFocus(): void {
    this.getUIContext()
      .getFocusController()
      .clearFocus();
  }

  private submit(): void {
    this.clearFocus();
    if (this.canSubmit) {
      this.actions.onSubmit();
    }
  }

  @Builder
  private buttons() {
    Button(this.submitLabel, { type: ButtonType.Normal })
      .id('authSubmit')
      .width('100%')
      .height(48)
      .margin({ top: 20 })
      .borderRadius(8)
      .fontSize(16)
      .fontWeight(FontWeight.Medium)
      .fontColor(this.canSubmit ? $r('app.color.field') : $r('app.color.ink'))
      .backgroundColor(this.canSubmit ? $r('app.color.primary') : $r('app.color.divider'))
      .enabled(this.canSubmit)
      .onClick(() => this.submit())
    Button(this.mode === AuthMode.Login ? '注册新账号' : '已有账号，去登录', { type: ButtonType.Normal })
      .id('authSwitchMode')
      .height(44)
      .margin({ top: 8 })
      .backgroundColor(Color.Transparent)
      .fontColor($r('app.color.link'))
      .fontSize(14)
      .enabled(!this.submitting && !this.pickingAvatar)
      .onClick(() => {
        this.clearFocus();
        this.actions.onSwitchMode();
      })
  }

  @Builder
  private form() {
    Column() {
      AuthCredentialsSection({
        mode: this.mode,
        email: this.email,
        password: this.password,
        verificationCode: this.verificationCode,
        inputsEnabled: this.inputsEnabled,
        sendCodeLabel: this.sendCodeLabel,
        canSendCode: this.canSendCode,
        error: this.error,
        onUpdateEmail: this.actions.onUpdateEmail,
        onUpdatePassword: this.actions.onUpdatePassword,
        onUpdateVerificationCode: this.actions.onUpdateVerificationCode,
        onSendVerificationCode: () => {
          this.clearFocus();
          this.actions.onSendVerificationCode();
        },
        onSubmit: () => this.submit()
      })
      if (this.mode === AuthMode.Register) {
        AuthOptionalProfileSection({
          nickname: this.nickname,
          nicknameTooLong: this.nicknameTooLong,
          avatarPath: this.avatarPath,
          avatarPickFailed: this.avatarPickFailed,
          inputsEnabled: this.inputsEnabled && !this.pickingAvatar,
          onUpdateNickname: this.actions.onUpdateNickname,
          onPickAvatar: () => {
            this.clearFocus();
            this.actions.onPickAvatar();
          },
          onClearAvatar: this.actions.onClearAvatar
        })
      }
      Column() {
        if (this.error) {
          Text(authFailureMessage(this.error))
            .width('100%')
            .fontSize(13)
            .lineHeight(18)
            .fontColor($r('app.color.error'))
            .margin({ top: 10 })
        }
        this.buttons()
      }
      .padding({ left: 16, right: 16 })
    }
    .width('100%')
    .padding({ top: 12, bottom: 24 })
  }

  build() {
    Column() {
      PageTopBar({ title: this.title, onBack: this.submitting ? undefined : this.actions.onBack })
      Scroll() {
        this.form()
      }
      .align(Alignment.Top)
      .layoutWeight(1)
      .onClick(() => this.clearFocus())
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '登录 · 浅色', colorMode: 'light' })
@ComponentV2
struct AuthLoginLightPreview {
  build() {
    AuthScreen({
      title: '登录',
      mode: AuthMode.Login,
      email: 'xiaoman@example.com',
      password: 'DemoPassword123',
      submitLabel: '登录',
      canSubmit: true
    })
  }
}

@Preview({ title: '登录失败 · 深色', colorMode: 'dark' })
@ComponentV2
struct AuthLoginDarkPreview {
  build() {
    AuthScreen({
      title: '登录',
      mode: AuthMode.Login,
      email: 'xiaoman@example.com',
      password: 'wrong',
      submitLabel: '登录',
      canSubmit: true,
      error: AuthFailureReason.InvalidCredentials
    })
  }
}

@Preview({ title: '注册倒计时 · 浅色', colorMode: 'light' })
@ComponentV2
struct AuthRegisterLightPreview {
  build() {
    AuthScreen({
      title: '创建账号',
      mode: AuthMode.Register,
      email: 'xiaoman@example.com',
      password: 'DemoPassword123',
      verificationCode: '123456',
      sendCodeLabel: '45s 后重发',
      submitLabel: '完成注册',
      canSubmit: true
    })
  }
}

@Preview({ title: '注册中 · 深色', colorMode: 'dark' })
@ComponentV2
struct AuthRegisterDarkPreview {
  build() {
    AuthScreen({
      title: '创建账号',
      mode: AuthMode.Register,
      email: 'xiaoman@example.com',
      password: 'DemoPassword123',
      verificationCode: '123456',
      sendCodeLabel: '45s 后重发',
      inputsEnabled: false,
      submitting: true,
      submitLabel: '注册中…',
      canSubmit: false
    })
  }
}

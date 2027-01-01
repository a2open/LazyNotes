import { AuthFailureReason, AuthMode } from '../../../core/generated/SharedEnums';
import { UserAvatar } from '../../../ui/component/UserAvatar';

/** 凭据区只接收表单字段和输入事件，不依赖页面会话。 */
@ComponentV2
export struct AuthCredentialsSection {
  @Require @Param mode: AuthMode;
  @Require @Param email: string;
  @Require @Param password: string;
  @Require @Param verificationCode: string;
  /** 共享层提供的发码、重发或冷却倒计时文案。 */
  @Require @Param sendCodeLabel: string;
  @Require @Param canSendCode: boolean;
  /** 提交期间锁定输入，发码期间仍允许更换邮箱。 */
  @Require @Param inputsEnabled: boolean;
  /** 仅对应字段显示错误边框。 */
  @Param error: AuthFailureReason | null = null;
  @Event onUpdateEmail: (email: string) => void;
  @Event onUpdatePassword: (password: string) => void;
  @Event onUpdateVerificationCode: (code: string) => void;
  @Event onSendVerificationCode: () => void;
  /** 密码键盘的完成键与页面提交按钮共用校验。 */
  @Event onSubmit: () => void;

  @Builder
  private fieldLabel(label: string) {
    Text(label)
      .fontSize(13)
      .fontColor($r('app.color.muted'))
  }

  @Builder
  private verificationCodeRow() {
    Column({ space: 6 }) {
      this.fieldLabel('验证码')
      Row({ space: 8 }) {
        TextInput({ text: this.verificationCode, placeholder: '邮箱验证码' })
          .id('authCode')
          .type(InputType.Number)
          .layoutWeight(1)
          .credentialStyle(this.inputsEnabled, this.error === AuthFailureReason.InvalidVerificationCode ||
            this.error === AuthFailureReason.VerificationExpired)
          .accessibilityText('邮箱验证码')
          .enterKeyType(EnterKeyType.Next)
          .onChange(this.onUpdateVerificationCode)
          .onSubmit(
            () => this.getUIContext()
              .getFocusController()
              .requestFocus('authPassword')
          )
        Button(this.sendCodeLabel, { type: ButtonType.Normal })
          .id('authSendCode')
          .height(46)
          .fontSize(13)
          .padding({ left: 4, right: 4 })
          .fontColor(this.canSendCode ? $r('app.color.link') : $r('app.color.ink'))
          .backgroundColor(Color.Transparent)
          .enabled(this.canSendCode)
          .onClick(this.onSendVerificationCode)
      }
      .width('100%')
    }
    .alignItems(HorizontalAlign.Start)
  }

  build() {
    Column({ space: 12 }) {
      Column({ space: 6 }) {
        this.fieldLabel('邮箱')
        TextInput({ text: this.email, placeholder: 'name@example.com' })
          .id('authEmail')
          .type(InputType.Email)
          .credentialStyle(this.inputsEnabled, this.error === AuthFailureReason.InvalidEmail ||
            this.error === AuthFailureReason.EmailAlreadyRegistered)
          .accessibilityText('邮箱')
          .enterKeyType(EnterKeyType.Next)
          .onChange(this.onUpdateEmail)
          .onSubmit(
            () => this.getUIContext()
              .getFocusController()
              .requestFocus(this.mode === AuthMode.Register ? 'authCode' : 'authPassword'))
      }
      .alignItems(HorizontalAlign.Start)

      if (this.mode === AuthMode.Register) {
        this.verificationCodeRow()
      }
      Column({ space: 6 }) {
        this.fieldLabel('密码')
        TextInput({ text: this.password, placeholder: this.mode === AuthMode.Register ? '8～60 位密码' : '请输入密码' })
          .id('authPassword')
          .type(this.mode === AuthMode.Register ? InputType.NEW_PASSWORD : InputType.Password)
          .credentialStyle(this.inputsEnabled, this.error === AuthFailureReason.InvalidCredentials ||
            this.error === AuthFailureReason.WeakPassword)
          .accessibilityText('密码')
          .enterKeyType(EnterKeyType.Done)
          .onChange(this.onUpdatePassword)
          .onSubmit(this.onSubmit)
      }
      .alignItems(HorizontalAlign.Start)

      if (this.mode === AuthMode.Register) {
        Text('密码需 8～60 位，至少包含大写字母、小写字母、数字或符号中的两种。')
          .fontSize(12)
          .lineHeight(17)
          .fontColor($r('app.color.muted'))
      }
    }
    .alignItems(HorizontalAlign.Start)
    .width('100%')
    .padding(16)
    .backgroundColor($r('app.color.field'))
  }
}

/** 注册资料可以全部跳过，缩略图仅在注册成功后交由账号会话上传。 */
@ComponentV2
export struct AuthOptionalProfileSection {
  @Require @Param nickname: string;
  @Param nicknameTooLong: boolean = false;
  /** 空值时使用内置人像，仅提供选择入口。 */
  @Param avatarPath: string | undefined = undefined;
  @Param avatarPickFailed: boolean = false;
  /** 选图和提交期间禁用资料操作。 */
  @Require @Param inputsEnabled: boolean;
  @Event onPickAvatar: () => void;
  @Event onClearAvatar: () => void;
  @Event onUpdateNickname: (input: string) => void;

  @Builder
  private avatarButton(label: string, action: () => void) {
    Button(label, { type: ButtonType.Normal })
      .height(44)
      .fontSize(13)
      .fontColor($r('app.color.link'))
      .backgroundColor(Color.Transparent)
      .padding({ left: 8, right: 8 })
      .enabled(this.inputsEnabled)
      .accessibilityText(label + '头像')
      .onClick(action)
  }

  build() {
    Column({ space: 8 }) {
      Row() {
        UserAvatar({ avatarPath: this.avatarPath, avatarSize: 44, cornerRadius: 8, contentDescription: '待设置头像' })
        Text('头像（可跳过）')
          .layoutWeight(1)
          .margin({ left: 12 })
          .fontSize(14)
          .fontColor($r('app.color.ink'))
        if (this.avatarPath) {
          this.avatarButton('移除', this.onClearAvatar)
          this.avatarButton('更换', this.onPickAvatar)
        } else {
          this.avatarButton('选择', this.onPickAvatar)
        }
      }
      .width('100%')
      if (this.avatarPickFailed) {
        Text('无法读取图片，请重新选择').fontSize(13).fontColor($r('app.color.error'))
      }
      Divider().strokeWidth(0.5).color($r('app.color.divider'))
      Text('昵称（可跳过）').fontSize(13).fontColor($r('app.color.muted'))
      TextInput({ text: this.nickname, placeholder: '默认显示「懒人」' })
        .id('authNickname')
        .credentialStyle(this.inputsEnabled, this.nicknameTooLong)
        .accessibilityText('昵称（可跳过）')
        .enterKeyType(EnterKeyType.Done)
        .onChange(this.onUpdateNickname)
        .onSubmit(() => this.getUIContext().getFocusController().clearFocus())
      if (this.nicknameTooLong) {
        Text('昵称最多 24 字').fontSize(13).fontColor($r('app.color.error'))
      }
    }
    .width('100%')
    .alignItems(HorizontalAlign.Start)
    .margin({ top: 12 })
    .padding(16)
    .backgroundColor($r('app.color.field'))
  }
}

@Extend(TextInput)
function credentialStyle(enabled: boolean, invalid: boolean) {
  .height(46)
  .fontSize(16)
  .fontColor($r('app.color.ink'))
  .placeholderColor($r('app.color.muted'))
  .backgroundColor($r('app.color.background'))
  .borderRadius(8)
  .borderWidth(1)
  .borderColor(invalid ? $r('app.color.error') : $r('app.color.divider'))
  .enabled(enabled)
}

@Preview({ title: '登录凭据', colorMode: 'light' })
@ComponentV2
struct AuthLoginFieldsPreview {
  build() {
    AuthCredentialsSection({
      mode: AuthMode.Login,
      email: 'xiaoman@example.com',
      password: '',
      verificationCode: '',
      inputsEnabled: true,
      sendCodeLabel: '',
      canSendCode: false
    })
  }
}

@Preview({ title: '注册验证码错误', colorMode: 'dark' })
@ComponentV2
struct AuthCodeErrorPreview {
  build() {
    AuthCredentialsSection({
      mode: AuthMode.Register,
      email: 'xiaoman@example.com',
      password: '',
      verificationCode: '123456',
      inputsEnabled: true,
      sendCodeLabel: '重新发送',
      canSendCode: true,
      error: AuthFailureReason.InvalidVerificationCode
    })
  }
}

@Preview({ title: '跳过注册资料', colorMode: 'light' })
@ComponentV2
struct AuthOptionalProfileLightPreview {
  build() {
    AuthOptionalProfileSection({ nickname: '', inputsEnabled: true })
  }
}

@Preview({ title: '昵称超限', colorMode: 'dark' })
@ComponentV2
struct AuthOptionalProfileDarkPreview {
  build() {
    AuthOptionalProfileSection({ nickname: '字'.repeat(25), nicknameTooLong: true, inputsEnabled: true })
  }
}

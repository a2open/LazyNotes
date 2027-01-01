import type { ChangePasswordState } from '../../../cpp/types/libkn/ffi_export';
import { AppDialogCard } from '../../ui/component/AppDialogs';

/** 仅本次弹窗持有凭据，成功后立即销毁输入区。 */
@ComponentV2
export struct ChangePasswordDialog {
  @Require @Param state: ChangePasswordState;
  @Event onDismiss: () => void;
  @Event onSendCode: () => void;
  /** 提交原始密码、两次新密码与本次邮箱验证码。 */
  @Event onSubmit: (old: string, password: string, confirmation: string, code: string) => void;
  @Local private old: string = '';
  @Local private password: string = '';
  @Local private confirmation: string = '';
  @Local private code: string = '';

  @Computed
  get canSubmit(): boolean {
    return !this.state.busy && this.state.sent && this.code.trim()
      .length > 0;
  }

  @Monitor('state')
  clearCompletedInputs(): void {
    if (this.state.completed) {
      this.old = '';
      this.password = '';
      this.confirmation = '';
      this.code = '';
    }
  }

  private submit(): void {
    if (this.state.completed) {
      this.onDismiss();
    } else if (this.canSubmit) {
      this.onSubmit(this.old, this.password, this.confirmation, this.code);
    }
  }

  @Builder
  private fields() {
    // 直接绑定本地输入，校验或发码更新状态时保留尚未修改的字段。
    TextInput({ placeholder: '当前密码', text: this.old })
      .id('currentPassword')
      .type(InputType.Password)
      .accessibilityText('当前密码')
      .securityInputStyle(!this.state.busy)
      .onChange((input: string) => {
        this.old = input;
      })
    TextInput({ placeholder: '新密码', text: this.password })
      .id('newPassword')
      .type(InputType.NEW_PASSWORD)
      .accessibilityText('新密码')
      .securityInputStyle(!this.state.busy)
      .onChange((input: string) => {
        this.password = input;
      })
    TextInput({ placeholder: '确认新密码', text: this.confirmation })
      .id('confirmPassword')
      .type(InputType.NEW_PASSWORD)
      .accessibilityText('确认新密码')
      .securityInputStyle(!this.state.busy)
      .onChange((input: string) => {
        this.confirmation = input;
      })
    Row({ space: 4 }) {
      TextInput({ placeholder: '邮箱验证码', text: this.code })
        .id('passwordCode')
        .layoutWeight(1)
        .type(InputType.Number)
        .securityInputStyle(!this.state.busy)
        .enterKeyType(EnterKeyType.Done)
        .onChange((input: string) => {
          this.code = input;
        })
        .onSubmit(() => this.submit())
      Button(this.state.sent ? '重新发送' : '获取验证码')
        .fontSize(13)
        .padding({ left: 6, right: 6 })
        .backgroundColor(Color.Transparent)
        .fontColor($r('app.color.link'))
        .enabled(!this.state.busy)
        .onClick(() => {
          this.code = '';
          this.onSendCode();
        })
    }
    .width('100%')
  }

  build() {
    AppDialogCard({
      title: '修改密码',
      confirmText: this.state.completed ? '完成' : (this.state.busy ? '处理中…' : '确认修改'),
      dismissText: this.state.completed ? null : '取消',
      canDismiss: !this.state.busy,
      canConfirm: this.state.completed || this.canSubmit,
      onDismiss: this.onDismiss,
      onConfirm: () => this.submit()
    }) {
      Column({ space: 10 }) {
        if (!this.state.completed) {
          this.fields()
        }
        if (this.state.message) {
          Text(this.state.message)
            .fontSize(14)
            .lineHeight(20)
            .fontColor($r('app.color.ink'))
        }
      }
      .alignItems(HorizontalAlign.Start)
      .width('100%')
    }
  }
}

@Extend(TextInput)
function securityInputStyle(enabled: boolean) {
  .enabled(enabled)
  .height(46)
  .fontSize(15)
  .fontColor($r('app.color.ink'))
  .placeholderColor($r('app.color.muted'))
  .backgroundColor($r('app.color.field'))
  .borderRadius(8)
}

@Preview({ title: '修改密码 · 浅色', colorMode: 'light' })
@ComponentV2
struct ChangePasswordLightPreview {
  build() {
    ChangePasswordDialog(
      {
        state: {
          busy: false,
          sent: false,
          completed: false,
          message: ''
        }
      })
  }
}

@Preview({ title: '修改密码 · 深色校验失败', colorMode: 'dark' })
@ComponentV2
struct ChangePasswordDarkPreview {
  build() {
    ChangePasswordDialog({
      state: {
        busy: false,
        sent: true,
        completed: false,
        message: '两次输入的新密码不一致'
      }
    })
  }
}

@Preview({ title: '修改密码 · 成功', colorMode: 'light' })
@ComponentV2
struct ChangePasswordDonePreview {
  build() {
    ChangePasswordDialog(
      {
        state: {
          busy: false,
          sent: true,
          completed: true,
          message: '密码已修改'
        }
      })
  }
}

import { DeleteAccountError, DeleteAccountStep } from '../../../core/generated/SharedEnums';
import { AppDialogCard } from '../../../ui/component/AppDialogs';

/** 先说明影响，再验证绑定邮箱。冻结后只允许续跑剩余步骤。 */
@ComponentV2
export struct DeleteAccountDialogCard {
  /** 空串时只提示绑定邮箱。 */
  @Param email: string = '';
  @Require @Param step: DeleteAccountStep;
  @Param code: string = '';
  /** 发码、核销或清理期间锁定输入与关闭。 */
  @Param busy: boolean = false;
  @Param error: DeleteAccountError | null = null;
  @Param cleanupStarted: boolean = false;
  @Param canSendCode: boolean = false;
  @Param canConfirmDelete: boolean = false;
  @Event onDismiss: () => void;
  @Event onSendCode: () => void;
  @Event onUpdateCode: (input: string) => void;
  /** 仅在邮箱验证或清理重试阶段触发。 */
  @Event onConfirm: () => void;

  @Computed
  get confirmText(): string {
    if (this.step === DeleteAccountStep.ConfirmImpact) {
      return this.busy ? '发送中…' : '发送验证码';
    }
    if (this.busy) {
      return '处理中…';
    }
    if (this.step === DeleteAccountStep.VerifyEmail) {
      return '确认注销';
    }
    return this.step === DeleteAccountStep.RetryCleanup ? '重试清理' : '重试本机清理';
  }

  @Computed
  get errorText(): string {
    switch (this.error) {
      case DeleteAccountError.SendCodeFailed:
        return '验证码发送失败，请检查网络后重试';
      case DeleteAccountError.CodeInvalid:
        return '验证码错误，请核对后重新输入';
      case DeleteAccountError.CodeExpired:
        return '验证码已过期，请点击「重发」重新获取';
      case DeleteAccountError.RemoteFailed:
        return '暂时无法确认注销进度，请重试';
      case DeleteAccountError.CleanupInterrupted:
        return '云端清理中断，已保留断点，请点击「重试清理」';
      case DeleteAccountError.LocalCleanupFailed:
        return '本机清理失败，请重试';
      default:
        return '';
    }
  }

  @Builder
  private verification() {
    Text('请输入发送至' + (this.email || '绑定邮箱') + '的验证码以确认永久注销。')
      .fontSize(14)
      .lineHeight(20)
      .fontColor($r('app.color.ink'))
    Row({ space: 8 }) {
      TextInput({ text: this.code, placeholder: '输入验证码' })
        .id('deleteCode')
        .type(InputType.Number)
        .layoutWeight(1)
        .fontSize(16)
        .fontColor($r('app.color.ink'))
        .placeholderColor($r('app.color.muted'))
        .backgroundColor($r('app.color.field'))
        .borderRadius(8)
        .enabled(!this.busy)
        .onChange(this.onUpdateCode)
      Button('重发')
        .fontSize(14)
        .backgroundColor(Color.Transparent)
        .fontColor($r('app.color.link'))
        .enabled(this.canSendCode)
        .onClick(this.onSendCode)
    }
    .width('100%')
  }

  @Builder
  private explanation() {
    if (this.step === DeleteAccountStep.ConfirmImpact) {
      Text('注销将永久删除该账号的云端笔记、标签、个人资料与私有头像，同时清除本机该账号的数据，包括尚未同步的笔记。此操作无法撤销。同一邮箱日后仅可重新注册为新账号。')
        .fontSize(14)
        .lineHeight(20)
        .fontColor($r('app.color.ink'))
      if (this.email) {
        Text('验证邮箱：' + this.email)
          .fontSize(13)
          .fontColor($r('app.color.muted'))
      }
    } else if (this.step === DeleteAccountStep.VerifyEmail) {
      this.verification()
    } else {
      Text(this.step === DeleteAccountStep.RetryCleanup ?
        '账号已在服务端冻结，但云端数据或头像清理中途失败。可从断点继续完成注销，无需重新验证邮箱。' :
        '云端账号已注销。本机数据或登录凭据尚未清理完，请解锁设备后重试。')
        .fontSize(14)
        .lineHeight(20)
        .fontColor($r('app.color.ink'))
    }
  }

  build() {
    AppDialogCard({
      title: '注销账号',
      confirmText: this.confirmText,
      dismissText: this.cleanupStarted ? '稍后处理' : '取消',
      confirmColor: this.step === DeleteAccountStep.ConfirmImpact ? $r('app.color.link') : $r('app.color.error'),
      canDismiss: !this.busy,
      canConfirm: this.step === DeleteAccountStep.ConfirmImpact ? this.canSendCode : this.canConfirmDelete,
      onDismiss: this.onDismiss,
      onConfirm: () => {
        if (this.step === DeleteAccountStep.ConfirmImpact) {
          this.onSendCode();
        } else {
          this.onConfirm();
        }
      }
    }) {
      Column({ space: 12 }) {
        this.explanation()
        if (this.errorText) {
          Text(this.errorText)
            .fontSize(13)
            .fontColor($r('app.color.error'))
        }
      }
      .alignItems(HorizontalAlign.Start)
      .width('100%')
    }
  }
}

@Preview({ title: '注销影响说明 · 浅色', colorMode: 'light' })
@ComponentV2
struct DeleteImpactPreview {
  build() {
    DeleteAccountDialogCard({ email: 'xiaoman@example.com', step: DeleteAccountStep.ConfirmImpact, canSendCode: true })
  }
}

@Preview({ title: '验证码过期 · 深色', colorMode: 'dark' })
@ComponentV2
struct DeleteCodePreview {
  build() {
    DeleteAccountDialogCard({
      email: 'xiaoman@example.com', step: DeleteAccountStep.VerifyEmail, code: '123456',
      error: DeleteAccountError.CodeExpired, canSendCode: true, canConfirmDelete: true
    })
  }
}

@Preview({ title: '云端清理中断 · 浅色', colorMode: 'light' })
@ComponentV2
struct DeleteRetryPreview {
  build() {
    DeleteAccountDialogCard({
      step: DeleteAccountStep.RetryCleanup, cleanupStarted: true,
      error: DeleteAccountError.CleanupInterrupted, canConfirmDelete: true
    })
  }
}

@Preview({ title: '本机清理失败 · 深色', colorMode: 'dark' })
@ComponentV2
struct DeleteLocalRetryPreview {
  build() {
    DeleteAccountDialogCard({
      step: DeleteAccountStep.LocalCleanupRetry, cleanupStarted: true,
      error: DeleteAccountError.LocalCleanupFailed, canConfirmDelete: true
    })
  }
}

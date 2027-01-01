import type { DeleteAccountDialogState, SignOutDialogState } from '../../../../cpp/types/libkn/ffi_export';
import { parseDeleteAccountError, parseDeleteAccountStep } from '../../../core/generated/SharedEnums';
import { AppDialogCard, AppDialogHost } from '../../../ui/component/AppDialogs';
import { DeleteAccountDialogCard } from './DeleteAccountDialogCard';

/** 退出和注销互斥，共用根页面的原生窗口。切换至游客后仍能提示本机清理失败。 */
@ComponentV2
export struct AccountExitDialogs {
  /** 为空时无退出确认或本机凭据重试。 */
  @Param signOut: SignOutDialogState | null = null;
  /** 为空时没有可见的注销弹窗，包括用户选择稍后处理的情形。 */
  @Param deletion: DeleteAccountDialogState | null = null;
  @Event onDismiss: () => void;
  @Event onConfirmSignOut: () => void;
  @Event onSendDeleteCode: () => void;
  @Event onUpdateDeleteCode: (code: string) => void;
  @Event onConfirmDeleteAccount: () => void;
  private readonly host: AppDialogHost = new AppDialogHost();

  @Monitor('signOut', 'deletion')
  syncDialog(): void {
    if (!this.signOut && !this.deletion) {
      this.host.close();
      return;
    }
    this.host.open(this.getUIContext(), () => {
      this.content();
    }, this.onDismiss, () => this.signOut?.canDismiss ?? this.deletion?.canDismiss ?? false);
  }

  aboutToDisappear(): void {
    this.host.close();
  }

  @Builder
  private content() {
    if (this.signOut) {
      SignOutDialogCard({
        dialog: this.signOut,
        onDismiss: this.onDismiss,
        onConfirm: this.onConfirmSignOut
      })
    } else if (this.deletion) {
      DeleteAccountDialogCard({
        email: this.deletion.email,
        step: parseDeleteAccountStep(this.deletion.step),
        code: this.deletion.code,
        busy: this.deletion.busy,
        error: parseDeleteAccountError(this.deletion.error),
        cleanupStarted: this.deletion.cleanupStarted,
        canSendCode: this.deletion.canSendCode,
        canConfirmDelete: this.deletion.canConfirmDelete,
        onSendCode: this.onSendDeleteCode,
        onUpdateCode: this.onUpdateDeleteCode,
        onDismiss: this.onDismiss,
        onConfirm: this.onConfirmDeleteAccount
      })
    }
  }

  build() {
    // 原生弹窗独立于导航栈，不占用页面布局或拦截时间线手势。
    Blank()
      .width(0)
      .height(0)
      .onAppear(() => this.syncDialog())
  }
}

/** 退出只清除登录凭据，失败后可重试。 */
@ComponentV2
struct SignOutDialogCard {
  @Require @Param dialog: SignOutDialogState;
  @Event onDismiss: () => void;
  @Event onConfirm: () => void;

  build() {
    AppDialogCard({
      title: '退出登录',
      confirmText: this.dialog.signingOut ? '退出中…' : (this.dialog.failed ? '重试退出' : '退出'),
      canConfirm: !this.dialog.signingOut,
      canDismiss: this.dialog.canDismiss,
      onDismiss: this.onDismiss,
      onConfirm: this.onConfirm
    }) {
      Column({ space: 10 }) {
        Text('退出后将返回游客模式，不会删除云端账号与数据。本机未同步的笔记会保留在当前账号空间，重新登录后可继续查看。')
          .fontSize(14)
          .lineHeight(20)
          .fontColor($r('app.color.ink'))
        if (this.dialog.failed) {
          Text('本机凭据清理失败，请确认设备已解锁后重试。')
            .fontSize(13)
            .fontColor($r('app.color.error'))
        }
      }
      .alignItems(HorizontalAlign.Start)
    }
  }
}

@Preview({ title: '退出登录 · 浅色', colorMode: 'light' })
@ComponentV2
struct SignOutLightPreview {
  build() {
    SignOutDialogCard({ dialog: { signingOut: false, failed: false, canDismiss: true } })
  }
}

@Preview({ title: '退出清理失败 · 深色', colorMode: 'dark' })
@ComponentV2
struct SignOutFailedPreview {
  build() {
    SignOutDialogCard({ dialog: { signingOut: false, failed: true, canDismiss: true } })
  }
}

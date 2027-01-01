import type { GuestMergeDialogState } from '../../../../cpp/types/libkn/ffi_export';
import { AppDialogCard, AppDialogHost } from '../../../ui/component/AppDialogs';

/** 登录后检测到本机游客笔记时的原生确认弹窗，挂在根页面以独立于导航栈切换。 */
@ComponentV2
export struct GuestMergeDialog {
  /** 为空时无待确认的游客笔记合并弹窗。 */
  @Param dialog: GuestMergeDialogState | null = null;
  @Event onDismiss: () => void;
  @Event onConfirm: () => void;
  private readonly host: AppDialogHost = new AppDialogHost();

  @Monitor('dialog')
  syncDialog(): void {
    if (!this.dialog) {
      this.host.close();
      return;
    }
    this.host.open(this.getUIContext(), () => {
      this.content();
    }, this.onDismiss, () => this.dialog?.canDismiss ?? false);
  }

  aboutToDisappear(): void {
    this.host.close();
  }

  @Builder
  private content() {
    if (this.dialog) {
      GuestMergeDialogCard({
        dialog: this.dialog,
        onDismiss: this.onDismiss,
        onConfirm: this.onConfirm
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

/** 游客笔记合并确认纯展示卡片，脱离原生窗口宿主以便独立预览与测试。 */
@ComponentV2
export struct GuestMergeDialogCard {
  @Require @Param dialog: GuestMergeDialogState;
  @Event onDismiss: () => void;
  @Event onConfirm: () => void;

  get confirmText(): string {
    if (this.dialog.merging) {
      return '合并中…';
    }
    if (this.dialog.failed && !this.dialog.needsCorrection) {
      return '重试合并';
    }
    return '合并';
  }

  get messageText(): string {
    return `将本机的 ${this.dialog.noteCount} 条游客笔记合并到 ${this.dialog.email}？选择「暂不合并」后数据仍保留在本机游客空间，退出账号后可继续查看。`;
  }

  get errorText(): string {
    if (!this.dialog.failed) {
      return '';
    }
    return this.dialog.needsCorrection
      ? '游客笔记已保留。请选择「暂不合并」，退出账号检查正文和标签，修正后重新登录。'
      : '合并写入失败，请重试。游客笔记仍保留在本机。';
  }

  build() {
    AppDialogCard({
      title: '合并游客笔记？',
      confirmText: this.confirmText,
      dismissText: '暂不合并',
      canDismiss: this.dialog.canDismiss,
      canConfirm: this.dialog.canConfirm,
      onDismiss: this.onDismiss,
      onConfirm: this.onConfirm
    }) {
      Column({ space: 8 }) {
        Text(this.messageText)
          .fontSize(14)
          .lineHeight(20)
          .fontColor($r('app.color.ink'))
        if (this.errorText.length > 0) {
          Text(this.errorText)
            .fontSize(13)
            .lineHeight(18)
            .fontColor($r('app.color.error'))
        }
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
    }
  }
}

@Preview({ title: '游客合并确认 · 浅色', colorMode: 'light' })
@ComponentV2
struct GuestMergeConfirmLightPreview {
  build() {
    GuestMergeDialogCard({
      dialog: {
        email: 'xiaoman@example.com',
        noteCount: 20,
        merging: false,
        failed: false,
        needsCorrection: false,
        canConfirm: true,
        canDismiss: true
      }
    })
  }
}

@Preview({ title: '游客笔记待修正 · 深色', colorMode: 'dark' })
@ComponentV2
struct GuestMergeInvalidInputDarkPreview {
  build() {
    GuestMergeDialogCard({
      dialog: {
        email: 'xiaoman@example.com',
        noteCount: 20,
        merging: false,
        failed: true,
        needsCorrection: true,
        canConfirm: false,
        canDismiss: true
      }
    })
  }
}

@Preview({ title: '游客合并失败 · 深色', colorMode: 'dark' })
@ComponentV2
struct GuestMergeFailedDarkPreview {
  build() {
    GuestMergeDialogCard({
      dialog: {
        email: 'xiaoman@example.com',
        noteCount: 20,
        merging: false,
        failed: true,
        needsCorrection: false,
        canConfirm: true,
        canDismiss: true
      }
    })
  }
}

@Preview({ title: '游客合并中 · 浅色', colorMode: 'light' })
@ComponentV2
struct GuestMergeMergingLightPreview {
  build() {
    GuestMergeDialogCard({
      dialog: {
        email: 'xiaoman@example.com',
        noteCount: 20,
        merging: true,
        failed: false,
        needsCorrection: false,
        canConfirm: false,
        canDismiss: false
      }
    })
  }
}

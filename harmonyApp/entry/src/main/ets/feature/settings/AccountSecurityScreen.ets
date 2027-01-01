import type { ChangePasswordState } from '../../../cpp/types/libkn/ffi_export';
import { ActionRow } from '../../ui/component/ActionRow';
import { AppDialogHost } from '../../ui/component/AppDialogs';
import { EmailRow } from '../../ui/component/EmailRow';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ChangePasswordDialog } from './ChangePasswordDialog';

/** 账号与安全。仅核验通过后允许新建改密和注销请求。 */
@ComponentV2
export struct AccountSecurityScreen {
  @Require @Param email: string;
  /** 当前账号已通过访问核验。 */
  @Param active: boolean = false;
  /** 注销弹窗会暂时禁用资料编辑，底页无需提示重登。 */
  @Param deletionVisible: boolean = false;
  /** 冻结后仍可通过注销行继续，不能再改密。 */
  @Param deletionPostponed: boolean = false;
  /** null 时关闭改密弹窗并销毁输入。 */
  @Param passwordState: ChangePasswordState | null = null;
  @Event onBack: () => void;
  @Event onOpenChangePassword: () => void;
  @Event onDismissChangePassword: () => void;
  /** 发送改密验证码至登录邮箱。 */
  @Event onSendCode: () => void;
  /** 仅提交本次改密输入。 */
  @Event onSubmit: (old: string, password: string, confirmation: string, code: string) => void;
  @Event onRequestDeleteAccount: () => void;
  private readonly dialog: AppDialogHost = new AppDialogHost();

  @Monitor('passwordState')
  syncDialog(): void {
    if (!this.passwordState) {
      this.dialog.close();
      return;
    }
    this.dialog.open(
      this.getUIContext(),
      () => {
        this.passwordCard();
      },
      this.onDismissChangePassword,
      () => !this.passwordState?.busy
    );
  }

  aboutToDisappear(): void {
    this.dialog.close();
  }

  @Builder
  private passwordCard() {
    if (this.passwordState) {
      ChangePasswordDialog({
        state: this.passwordState,
        onDismiss: this.onDismissChangePassword,
        onSendCode: this.onSendCode,
        onSubmit: this.onSubmit
      })
    }
  }

  build() {
    Column() {
      PageTopBar({ title: '账号与安全', onBack: this.onBack })
      Scroll() {
        Column({ space: 12 }) {
          Column() {
            EmailRow({ title: '登录邮箱', email: this.email })
            Divider()
              .strokeWidth(0.5)
              .color($r('app.color.divider'))
              .margin({ left: 17 })
            ActionRow({
              title: '修改密码',
              actionEnabled: this.active && !this.deletionPostponed,
              onAction: this.onOpenChangePassword
            })
          }
          .backgroundColor($r('app.color.field'))

          ActionRow({
            title: this.deletionPostponed ? '继续清理注销账号' : '注销账号',
            destructive: true,
            showChevron: false,
            actionEnabled: this.active || this.deletionPostponed,
            onAction: this.onRequestDeleteAccount
          })
          if (!this.active && !this.deletionVisible && !this.deletionPostponed) {
            Text('请检查网络或重新登录后再试')
              .fontSize(13)
              .fontColor($r('app.color.muted'))
          }
        }
        .width('100%')
        .padding({ top: 12, bottom: 24 })
      }
      .align(Alignment.Top)
      .layoutWeight(1)
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
    .onAppear(() => this.syncDialog())
  }
}

@Preview({ title: '账号与安全 · 浅色', colorMode: 'light' })
@ComponentV2
struct AccountSecurityLightPreview {
  build() {
    AccountSecurityScreen({
      email: 'xiaoman@example.com', active: true, onBack: () => {
      }
    })
  }
}

@Preview({ title: '账号与安全 · 深色', colorMode: 'dark' })
@ComponentV2
struct AccountSecurityDarkPreview {
  build() {
    AccountSecurityScreen({
      email: 'xiaoman@example.com', active: true, onBack: () => {
      }
    })
  }
}

@Preview({ title: '账号与安全 · 等待核验', colorMode: 'light' })
@ComponentV2
struct AccountSecurityOfflinePreview {
  build() {
    AccountSecurityScreen({
      email: 'xiaoman@example.com', onBack: () => {
      }
    })
  }
}

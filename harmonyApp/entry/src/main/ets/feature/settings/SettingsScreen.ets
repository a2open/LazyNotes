import { ActionRow } from '../../ui/component/ActionRow';
import { AppDialogHost } from '../../ui/component/AppDialogs';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { AboutDialogCard } from './components/AboutDialogCard';

/** 游客仅显示关于。已冻结的账号需先完成清理，不能再发起普通退出。 */
@ComponentV2
export struct SettingsScreen {
  @Param signedIn: boolean = false;
  @Param deletionPostponed: boolean = false;
  /** 空串表示未取得版本号，隐藏版本摘要。 */
  @Require @Param versionName: string;
  @Event onBack: () => void;
  @Event onOpenAccountSecurity: () => void;
  @Event onRequestSignOut: () => void;
  private readonly about: AppDialogHost = new AppDialogHost();

  aboutToDisappear(): void {
    this.about.close();
  }

  @Builder
  private aboutCard() {
    AboutDialogCard({ versionName: this.versionName, onDismiss: () => this.about.close() })
  }

  private showAbout(): void {
    this.about.open(this.getUIContext(), () => {
      this.aboutCard();
    }, () => this.about.close());
  }

  build() {
    Column() {
      PageTopBar({ title: '设置', onBack: this.onBack })
      Scroll() {
        Column({ space: 12 }) {
          if (this.signedIn) {
            ActionRow({ title: '账号与安全', onAction: this.onOpenAccountSecurity })
          }
          ActionRow({
            title: '关于懒人笔记',
            trailingText: this.versionName ? 'v' + this.versionName : undefined,
            onAction: () => this.showAbout()
          })
          if (this.signedIn && !this.deletionPostponed) {
            Button('退出登录', { type: ButtonType.Normal })
              .id('signOut')
              .fontSize(16)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.ink'))
              .backgroundColor($r('app.color.field'))
              .width('100%')
              .height(52)
              .onClick(this.onRequestSignOut)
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
  }
}

@Preview({ title: '设置 · 游客', colorMode: 'light' })
@ComponentV2
struct SettingsGuestPreview {
  build() {
    SettingsScreen({
      versionName: '0.2.0', onBack: () => {
      }
    })
  }
}

@Preview({ title: '设置 · 已登录浅色', colorMode: 'light' })
@ComponentV2
struct SettingsLightPreview {
  build() {
    SettingsScreen({
      signedIn: true, versionName: '0.2.0', onBack: () => {
      }
    })
  }
}

@Preview({ title: '设置 · 已登录深色', colorMode: 'dark' })
@ComponentV2
struct SettingsDarkPreview {
  build() {
    SettingsScreen({
      signedIn: true, versionName: '0.2.0', onBack: () => {
      }
    })
  }
}

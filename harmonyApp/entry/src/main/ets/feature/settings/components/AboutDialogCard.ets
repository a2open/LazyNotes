import { AppDialogCard } from '../../../ui/component/AppDialogs';

/** 应用简介，包信息读取失败时省略版本行。 */
@ComponentV2
export struct AboutDialogCard {
  @Require @Param versionName: string;
  @Event onDismiss: () => void;

  build() {
    AppDialogCard({
      title: '懒人笔记',
      confirmText: '知道了',
      dismissText: null,
      canConfirm: true,
      onConfirm: this.onDismiss
    }) {
      Column({ space: 8 }) {
        if (this.versionName) {
          Text('版本 ' + this.versionName)
            .fontSize(14)
            .fontColor($r('app.color.muted'))
        }
        Text('像给自己发消息一样，随手记下灵感与生活，离线可用，之后再慢慢整理。')
          .fontSize(14)
          .lineHeight(20)
          .fontColor($r('app.color.ink'))
      }
      .alignItems(HorizontalAlign.Start)
    }
  }
}

@Preview({ title: '关于 · 浅色', colorMode: 'light' })
@ComponentV2
struct AboutLightPreview {
  build() {
    AboutDialogCard({ versionName: '0.2.0' })
  }
}

@Preview({ title: '关于 · 深色', colorMode: 'dark' })
@ComponentV2
struct AboutDarkPreview {
  build() {
    AboutDialogCard({ versionName: '0.2.0' })
  }
}

/** 整行可点击的导航入口。标题作为按钮的无障碍名称，图标不单独朗读。 */
@ComponentV2
export struct ActionRow {
  /** 必填的入口名称，过长时单行省略，读屏保留全文。 */
  @Require @Param title: string;
  /** 可选的单色图标，未传时标题直接靠左，不预留图标位置。 */
  @Param leadingIcon: Resource | undefined = undefined;
  /** 标题右侧的当前值，未传时不占位。 */
  @Param trailingText: string | undefined = undefined;
  /** 危险操作采用警示色，直接执行的操作可隐藏右箭头。 */
  @Param destructive: boolean = false;
  @Param showChevron: boolean = true;
  /** 禁用时保留当前值，整行不可点击。 */
  @Param actionEnabled: boolean = true;
  /** 点击整行或通过读屏激活时触发，未传时不执行操作。 */
  @Event onAction: () => void;

  build() {
    Button({ type: ButtonType.Normal }) {
      Row() {
        if (this.leadingIcon) {
          Image(this.leadingIcon)
            .width(22)
            .height(22)
            .fillColor($r('app.color.ink'))
            .margin({ right: 14 })
        }
        Text(this.title)
          .layoutWeight(this.trailingText ? 0 : 1)
          .fontSize(16)
          .fontColor(this.destructive ? $r('app.color.error') : $r('app.color.ink'))
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
        if (this.trailingText) {
          Text(this.trailingText)
            .layoutWeight(1)
            .margin({ left: 16 })
            .textAlign(TextAlign.End)
            .fontSize(14)
            .fontColor($r('app.color.muted'))
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
        }
        if (this.showChevron) {
          SymbolGlyph($r('sys.symbol.chevron_right'))
            .fontSize(16)
            .fontColor([$r('app.color.muted')])
            .margin({ left: 8 })
        }
      }
      .width('100%')
      .padding({ left: 17, right: 17, top: 15, bottom: 15 })
    }
    .width('100%')
    .backgroundColor($r('app.color.field'))
    .enabled(this.actionEnabled)
    .accessibilityText(this.trailingText ? this.title + '，' + this.trailingText : this.title)
    .onClick(this.onAction)
  }
}

@Preview({ title: '带图标的入口', colorMode: 'light' })
@ComponentV2
struct ActionRowLightPreview {
  build() {
    ActionRow({ title: '查看聊天记录', leadingIcon: $r('app.media.search') })
  }
}

@Preview({ title: '纯文字入口', colorMode: 'dark' })
@ComponentV2
struct ActionRowDarkPreview {
  build() {
    ActionRow({ title: '设置' })
  }
}

/** 登录邮箱为只读文本，过长时显示省略号。 */
@ComponentV2
export struct EmailRow {
  @Param title: string = '邮箱';
  @Require @Param email: string;

  build() {
    Row({ space: 16 }) {
      Text(this.title)
        .fontSize(16)
        .fontColor($r('app.color.ink'))
      Text(this.email)
        .layoutWeight(1)
        .textAlign(TextAlign.End)
        .fontSize(14)
        .fontColor($r('app.color.muted'))
        .maxLines(1)
        .textOverflow({ overflow: TextOverflow.Ellipsis })
    }
    .width('100%')
    .padding({ left: 17, right: 17, top: 15, bottom: 15 })
  }
}

@Preview({ title: '只读邮箱 · 浅色', colorMode: 'light' })
@ComponentV2
struct EmailRowLightPreview {
  build() {
    EmailRow({ email: 'xiaoman@example.com' })
  }
}

@Preview({ title: '长邮箱 · 深色', colorMode: 'dark' })
@ComponentV2
struct EmailRowDarkPreview {
  build() {
    EmailRow({ title: '登录邮箱', email: 'xiaoman.long.address@example.com' })
  }
}

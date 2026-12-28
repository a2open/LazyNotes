import { LengthMetrics } from '@kit.ArkUI';

/** 短标签随内容收缩，优先整块换行，单个超宽标签在内部折行。 */
@Component
export struct NoteBubbleTags {
  @Prop tags: string[] = [];

  build() {
    Flex({
      wrap: FlexWrap.Wrap,
      space: { main: LengthMetrics.vp(6), cross: LengthMetrics.vp(5) }
    }) {
      ForEach(this.tags, (tag: string) => {
        Text('#' + tag).fontSize(13).fontWeight(FontWeight.Medium).lineHeight(18)
          .wordBreak(WordBreak.BREAK_ALL).fontColor($r('app.color.bubble_tag'))
          .padding({ left: 6, right: 6, top: 2, bottom: 2 })
          .borderRadius(4).backgroundColor($r('app.color.bubble_tag_background'))
          .accessibilityText('标签 ' + tag)
      }, (tag: string) => tag)
    }.width(LayoutPolicy.wrapContent)
  }
}

@Preview({ title: '多个短标签', colorMode: 'light' })
@Component
struct ShortTagsPreview {
  build() {
    Column() {
      NoteBubbleTags({ tags: ['户外', '灵感'] })
    }.padding(12).backgroundColor($r('app.color.bubble'))
  }
}

@Preview({ title: '标签折行', colorMode: 'dark' })
@Component
struct WrappingTagsPreview {
  build() {
    Column() {
      NoteBubbleTags({ tags: ['咖啡', '咖啡日常与手冲记录超长标签名称示例', '阅读'] })
    }.width(180).padding(12).backgroundColor($r('app.color.bubble'))
  }
}

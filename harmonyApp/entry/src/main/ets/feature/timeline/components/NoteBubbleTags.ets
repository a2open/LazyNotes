import type { NoteTag } from '../../../../cpp/types/libkn/ffi_export';
import { LengthMetrics } from '@kit.ArkUI';

/** 短标签随内容收缩，优先整块换行，单个超宽标签在内部折行。 */
@ComponentV2
export struct NoteBubbleTags {
  /** 按显示顺序排列，默认不展示标签。缺少 ID 时只读。 */
  @Param tags: NoteTag[] = [];
  /** 仅已入库标签可按 ID 检索。 */
  @Event onTagClick: (id: string) => void;

  build() {
    Flex({
      wrap: FlexWrap.Wrap,
      space: { main: LengthMetrics.vp(6), cross: LengthMetrics.vp(5) }
    }) {
      Repeat<NoteTag>(this.tags)
        .each((ri: RepeatItem<NoteTag>) => {
          Text('#' + ri.item.name)
            .fontSize(13)
            .fontWeight(FontWeight.Medium)
            .lineHeight(18)
            .wordBreak(WordBreak.BREAK_ALL)
            .fontColor($r('app.color.bubble_tag'))
            .padding({
              left: 6,
              right: 6,
              top: 2,
              bottom: 2
            })
            .borderRadius(4)
            .backgroundColor($r('app.color.bubble_tag_background'))
            .accessibilityText('标签 ' + ri.item.name)
            .onClick(ri.item.id === null ? undefined : () => this.onTagClick(ri.item.id!))
        })
        // 保存落库后名称不变但 ID 从空变为有效值，重建点击事件。
        .key((tag: NoteTag): string => tag.id === null ? 'pending:' + tag.name : 'saved:' + tag.id)
    }
    .width(LayoutPolicy.wrapContent)
  }
}

@Preview({ title: '多个短标签', colorMode: 'light' })
@ComponentV2
struct ShortTagsPreview {
  build() {
    Column() {
      NoteBubbleTags({ tags: [{ id: '1', name: '户外' }, { id: '2', name: '灵感' }] })
    }
    .padding(12)
    .backgroundColor($r('app.color.bubble'))
  }
}

@Preview({ title: '标签折行', colorMode: 'dark' })
@ComponentV2
struct WrappingTagsPreview {
  build() {
    Column() {
      NoteBubbleTags({ tags: [
        { id: '1', name: '咖啡' },
        { id: '2', name: '咖啡日常与手冲记录超长标签名称示例' },
        { id: null, name: '阅读' }
      ] })
    }
    .width(180)
    .padding(12)
    .backgroundColor($r('app.color.bubble'))
  }
}

import { LengthMetrics } from '@kit.ArkUI';
import type { NoteTag, SearchResult } from '../../../../cpp/types/libkn/ffi_export';
import { formatNoteTime } from '../../../ui/format/NoteTimeFormatter';

@ComponentV2
struct SearchResultRow {
  /** 单条笔记快照，正文最多四行，时间和标签按顺序换行。 */
  @Require @Param result: SearchResult;

  build() {
    Column({ space: 6 }) {
      Text(this.result.body)
        .fontSize(15)
        .lineHeight(22)
        .fontColor($r('app.color.ink'))
        .maxLines(4)
        .textOverflow({ overflow: TextOverflow.Ellipsis })

      Flex({ wrap: FlexWrap.Wrap, space: { main: LengthMetrics.vp(8), cross: LengthMetrics.vp(4) } }) {
        Text(formatNoteTime(this.result.createdAtMs))
          .fontSize(12)
          .fontColor($r('app.color.muted'))
        Repeat<NoteTag>(this.result.tags)
          .each((tag: RepeatItem<NoteTag>) => {
            Text('#' + tag.item.name)
              .fontSize(12)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.link'))
          })
          .key((tag: NoteTag): string => tag.id ?? tag.name)
      }
    }
    .alignItems(HorizontalAlign.Start)
    .width('100%')
    .backgroundColor($r('app.color.field'))
    .padding(
      {
        left: 16,
        right: 16,
        top: 13,
        bottom: 13
      })
  }
}

/** 仅为可见结果构建正文、创建时间和标签。 */
@ComponentV2
export struct SearchResultList {
  @Require @Param results: SearchResult[];
  /** 刷新或失败时旧结果仍可滚动查看，默认禁止定位。 */
  @Param canSelectResult: boolean = false;
  /** 返回所选笔记的稳定 ID，不依赖结果顺序。 */
  @Event onSelectNote: (id: string) => void;

  build() {
    List() {
      ListItem() {
        Text(`${this.results.length} 条笔记`)
          .fontSize(13)
          .fontColor($r('app.color.muted'))
          .padding({ left: 16, top: 10, bottom: 10 })
      }

      Repeat<SearchResult>(this.results)
        .each((item: RepeatItem<SearchResult>) => {
          ListItem() {
            SearchResultRow({ result: item.item })
          }
          .accessibilityGroup(true)
          .accessibilityRole(AccessibilityRoleType.BUTTON)
          .enabled(this.canSelectResult)
          .onClick(() => this.onSelectNote(item.item.id))
        })
        .key((result: SearchResult): string => result.id)
        .virtualScroll()
    }
    .width('100%')
    .height('100%')
    .divider({ strokeWidth: 0.5, color: $r('app.color.divider'), startMargin: 16 })
    .onScrollStart(
      () => this.getUIContext()
        .getFocusController()
        .clearFocus())
  }
}

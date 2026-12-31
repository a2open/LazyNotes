import type { NoteRow } from '../../../../cpp/types/libkn/ffi_export';
import { sampleRows, savingRows } from '../TimelinePreviewFixtures';
import { NoteRowItem } from './NoteRowItem';

/** 短列表靠顶，超过一屏时首屏和发送定位到最新笔记。 */
@ComponentV2
export struct TimelineList {
  @Param rows: NoteRow[] = [];
  /** 当前正在编辑的笔记 ID，用于高亮对应行；为 null 时不高亮。 */
  @Param editingId: string | null = null;
  /** 是否允许写入操作，透传至每条笔记行的重试按钮与菜单，默认 false。 */
  @Param canWrite: boolean = false;
  /** 待定位的目标笔记 ID；非 null 时在下一帧滚动至对应行并回调确认。 */
  @Param scroll: string | null = null;
  /** 仅已入库标签可按 ID 检索。 */
  @Event onTagClick: (id: string) => void;
  /** 头像与顶栏更多进入同一主页。 */
  @Event onOpenProfile: () => void;
  /** 请求编辑对应的笔记。 */
  @Event onRequestEdit: (id: string) => void;
  /** 打开已保存笔记的标签面板。 */
  @Event onEditTags: (id: string) => void;
  /** 请求删除对应的笔记。 */
  @Event onDeleteNote: (id: string) => void;
  /** 只重试指定失败项。 */
  @Event onRetrySave: (id: string) => void;
  /** 定位到目标行后通知页面。 */
  @Event onAcknowledgeScroll: (id: string) => void;
  private scroller: Scroller = new Scroller();

  @Monitor('scroll')
  onScrollChange(): void {
    this.scrollToNote();
  }

  private scrollToNote(): void {
    if (this.scroll === null) {
      return;
    }
    // 下一帧按最新目标和行顺序定位。
    this.getUIContext().postFrameCallback({
      onIdle: () => {},
      onFrame: () => {
        const id = this.scroll;
        if (id === null) {
          return;
        }
        // 首屏和发送通常定位到末行，从后向前查找可减少跨语言读取 ID。
        const rows = this.rows;
        for (let index = rows.length - 1; index >= 0; index--) {
          if (rows[index].id === id) {
            this.scroller.scrollToIndex(index, false, ScrollAlign.END);
            this.onAcknowledgeScroll(id);
            break;
          }
        }
      }
    });
  }

  build() {
    List({ scroller: this.scroller }) {
      // 懒加载模式下 Repeat 追踪数组项引用变化，按笔记 ID 稳定复用节点并在内容变更时同步更新。
      Repeat<NoteRow>(this.rows)
        .each((ri: RepeatItem<NoteRow>) => {
          ListItem() {
            NoteRowItem({
              note: ri.item,
              editing: ri.item.id === this.editingId,
              canWrite: this.canWrite,
              onTagClick: this.onTagClick,
              onAvatarClick: this.onOpenProfile,
              onRequestEdit: this.onRequestEdit,
              onEditTags: this.onEditTags,
              onDeleteNote: this.onDeleteNote,
              onRetrySave: this.onRetrySave
            })
          }
        })
        .key((note: NoteRow): string => note.id)
        .virtualScroll()
    }
    .width('100%')
    // 短列表由外层靠顶摆放，超过可用高度后从末尾布局。
    .height(LayoutPolicy.wrapContent)
    .stackFromEnd(true)
    .contentStartOffset(10)
    .contentEndOffset(10)
    .onScrollStart(() => this.getUIContext().getFocusController().clearFocus())
    .onAppear(() => this.scrollToNote())
  }
}

@Preview({ title: '短列表靠顶与时间分组', colorMode: 'light' })
@ComponentV2
struct TimelineListLightPreview {
  build() {
    TimelineList({ rows: sampleRows })
      .height(560)
  }
}

@Preview({ title: '受限高度下显示最新笔记', colorMode: 'dark' })
@ComponentV2
struct TimelineListDarkPreview {
  build() {
    TimelineList({ rows: savingRows, canWrite: true })
      .height(200)
  }
}

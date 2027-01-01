import { parseScrollMode, ScrollMode } from '../../../core/generated/SharedEnums';
import type { NoteRow, ScrollRequest } from '../../../../cpp/types/libkn/ffi_export';
import { sampleRows, savingRows } from '../TimelinePreviewFixtures';
import { NoteRowItem } from './NoteRowItem';

/** 短列表靠顶，超过一屏时首屏和发送定位到最新笔记。 */
@ComponentV2
export struct TimelineList {
  /** 当前身份的头像，未设置时使用内置人像。 */
  @Param avatarPath: string | undefined = undefined;
  @Param rows: NoteRow[] = [];
  /** 当前正在编辑的笔记 ID，用于高亮对应行；为 null 时不高亮。 */
  @Param editingId: string | null = null;
  /** 是否允许写入操作，透传至每条笔记行的重试按钮与菜单，默认 false。 */
  @Param canWrite: boolean = false;
  /** 仅传入共享层允许执行的请求，空值保留当前位置。 */
  @Param scrollRequest: ScrollRequest | null = null;
  /** 搜索定位后短暂描边的笔记 ID，空值不影响编辑高亮。 */
  @Param highlightedId: string | null = null;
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
  /** 云端同步失败时唤醒笔记与标签推拉重试。 */
  @Event onRetrySync: () => void;
  /** 定位到目标行后通知页面。 */
  @Event onAcknowledgeScroll: (id: string) => void;
  private scroller: Scroller = new Scroller();

  /** 列表出现和请求更新可能发生在同一帧，只调度一次并在执行时读取最新目标。 */
  private framePending: boolean = false;

  @Monitor('scrollRequest')
  onScrollChange(): void {
    this.scrollToNote();
  }

  private scrollToNote(): void {
    if (!this.scrollRequest || this.framePending) {
      return;
    }
    this.framePending = true;
    this.getUIContext()
      .postFrameCallback({
        onIdle: () => {
        },
        onFrame: () => {
          this.framePending = false;
          const request = this.scrollRequest;
          if (!request) {
            return;
          }
          const id = request.id;
          const index = this.rows.findIndex(row => row.id === id);
          if (index < 0) {
            return;
          }
          // 搜索展示长笔记开头，首屏和发送继续展示末尾。
          const locate = parseScrollMode(request.mode) === ScrollMode.Locate;
          this.scroller.scrollToIndex(index, false, locate ? ScrollAlign.START : ScrollAlign.END);
          this.onAcknowledgeScroll(id);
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
              avatarPath: this.avatarPath,
              note: ri.item,
              editing: ri.item.id === this.editingId,
              isHighlighted: ri.item.id === this.highlightedId,
              canWrite: this.canWrite,
              onTagClick: this.onTagClick,
              onAvatarClick: this.onOpenProfile,
              onRequestEdit: this.onRequestEdit,
              onEditTags: this.onEditTags,
              onDeleteNote: this.onDeleteNote,
              onRetrySave: this.onRetrySave,
              onRetrySync: this.onRetrySync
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
    .onScrollStart(
      () => this.getUIContext()
        .getFocusController()
        .clearFocus())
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

import { NoteRow } from '../TimelineModels';
import { sampleRows, savingRows } from '../TimelinePreviewFixtures';
import { NoteRowItem } from './NoteRowItem';

/** 首屏和发送时靠底对齐。编辑和后台刷新保留滚动位置。 */
@ComponentV2
export struct TimelineList {
  @Param rows: NoteRow[] = [];
  @Param editingId: string = '';
  @Param loading: boolean = false;
  @Param readFailed: boolean = false;
  @Param canWrite: boolean = false;
  @Param scroll: string = '';
  /** 请求编辑对应的笔记。 */
  @Event onRequestEdit: (id: string) => void;
  /** 请求删除对应的笔记。 */
  @Event onDeleteNote: (id: string) => void;
  /** 只重试指定失败项。 */
  @Event onRetrySave: (id: string) => void;
  /** 空列表读取失败时重试。 */
  @Event onRetryRead: () => void;
  /** 定位到目标行后通知页面。 */
  @Event onAcknowledgeScroll: (id: string) => void;
  private scroller: Scroller = new Scroller();
  private timer: number = -1;
  private atEnd: boolean = true;

  aboutToDisappear(): void {
    clearTimeout(this.timer);
  }

  @Monitor('scroll')
  onScrollChange(): void {
    this.scrollToNote();
  }

  private scrollToNote(): void {
    clearTimeout(this.timer);
    if (!this.scroll) {
      return;
    }
    // 等待本轮列表布局完成，合并连续发送产生的定位请求。
    this.timer = setTimeout(() => {
      const index = this.rows.findIndex((item: NoteRow) => item.id === this.scroll);
      if (index < 0) {
        return;
      }
      this.scroller.scrollToIndex(index, false, ScrollAlign.END);
      this.onAcknowledgeScroll(this.scroll);
    }, 16);
  }

  private keepVisible(): void {
    // 键盘和多行输入压缩列表时，优先保留正在编辑的气泡。浏览旧笔记时不跳回尾部。
    if (this.editingId) {
      const index = this.rows.findIndex((item: NoteRow) => item.id === this.editingId);
      if (index >= 0) {
        this.scroller.scrollToIndex(index, false, ScrollAlign.AUTO);
      }
    } else if (this.atEnd) {
      this.scroller.scrollEdge(Edge.Bottom);
    }
  }

  build() {
    Stack() {
      if (this.rows.length) {
        List({ scroller: this.scroller }) {
          // 懒加载模式下 Repeat 追踪数组项引用变化，按笔记 ID 稳定复用节点并在内容变更时同步更新。
          Repeat<NoteRow>(this.rows)
            .each((ri: RepeatItem<NoteRow>) => {
              ListItem() {
                NoteRowItem({
                  note: ri.item,
                  editing: ri.item.id === this.editingId,
                  canWrite: this.canWrite,
                  onRequestEdit: this.onRequestEdit,
                  onDeleteNote: this.onDeleteNote,
                  onRetrySave: this.onRetrySave
                })
              }
            })
            .key((note: NoteRow): string => note.id)
            .virtualScroll({ totalCount: this.rows.length })
        }
        .width('100%')
        .height('100%')
        .contentStartOffset(10)
        .contentEndOffset(10)
        .onAppear(() => this.scrollToNote())
        .onDidScroll((offset: number) => {
          if (offset !== 0) {
            this.atEnd = this.scroller.isAtEnd();
          }
        })
        .onSizeChange((before, after) => {
          if (Number(after.height) < Number(before.height)) {
            this.keepVisible();
          }
        })
      } else if (this.loading) {
        LoadingProgress()
          .width(32)
          .height(32)
          .color($r('app.color.primary'))
      } else if (this.readFailed) {
        Column({ space: 8 }) {
          Text('加载失败，点击重试')
            .fontSize(15)
            .fontColor($r('app.color.error'))
          Button('重试')
            .fontSize(15)
            .height(44)
            .backgroundColor(Color.Transparent)
            .fontColor($r('app.color.primary'))
            .onClick(this.onRetryRead)
        }
      } else {
        Column({ space: 8 }) {
          Image($r('app.media.timeline_empty'))
            .width(48)
            .height(48)
            .margin({ bottom: 4 })
            .accessibilityLevel('no')
          Text('记录此刻的想法')
            .fontSize(18)
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.ink'))
          Text('像给自己发消息一样，随手记下生活。')
            .fontSize(14)
            .fontColor($r('app.color.muted'))
        }
      }
    }
    .width('100%')
    .height('100%')
    .padding({ left: 13, right: 13 })
    .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '时间分组与只读菜单', colorMode: 'light' })
@ComponentV2
struct TimelineListLightPreview {
  build() {
    TimelineList({ rows: sampleRows })
  }
}

@Preview({ title: '保存进度与失败重试', colorMode: 'dark' })
@ComponentV2
struct TimelineListDarkPreview {
  build() {
    TimelineList({ rows: savingRows, canWrite: true })
  }
}

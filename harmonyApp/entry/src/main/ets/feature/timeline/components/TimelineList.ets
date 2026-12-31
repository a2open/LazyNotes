import type { NoteRow } from '../../../../cpp/types/libkn/ffi_export';
import { ViewState } from '../../../core/generated/SharedEnums';
import { sampleRows, savingRows } from '../TimelinePreviewFixtures';
import { NoteRowItem } from './NoteRowItem';

/** 短列表靠顶，超过一屏时首屏和发送定位到最新笔记。 */
@ComponentV2
export struct TimelineList {
  @Param rows: NoteRow[] = [];
  @Param editingId: string | null = null;
  @Require @Param viewState: ViewState;
  @Param canWrite: boolean = false;
  @Param scroll: string | null = null;
  /** 头像与顶栏更多进入同一主页。 */
  @Event onOpenProfile: () => void;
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
    Stack({ alignContent: this.viewState === ViewState.Success ? Alignment.Top : Alignment.Center }) {
      if (this.viewState === ViewState.Success) {
        List({ scroller: this.scroller }) {
          // 懒加载模式下 Repeat 追踪数组项引用变化，按笔记 ID 稳定复用节点并在内容变更时同步更新。
          Repeat<NoteRow>(this.rows)
            .each((ri: RepeatItem<NoteRow>) => {
              ListItem() {
                NoteRowItem({
                  note: ri.item,
                  editing: ri.item.id === this.editingId,
                  canWrite: this.canWrite,
                  onAvatarClick: this.onOpenProfile,
                  onRequestEdit: this.onRequestEdit,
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
        .onAppear(() => this.scrollToNote())
      } else if (this.viewState === ViewState.Loading) {
        LoadingProgress()
          .width(32)
          .height(32)
          .color($r('app.color.primary'))
      } else if (this.viewState === ViewState.Failure) {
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

@Preview({ title: '短列表靠顶与时间分组', colorMode: 'light' })
@ComponentV2
struct TimelineListLightPreview {
  build() {
    TimelineList({ viewState: ViewState.Success, rows: sampleRows })
      .height(560)
  }
}

@Preview({ title: '受限高度下显示最新笔记', colorMode: 'dark' })
@ComponentV2
struct TimelineListDarkPreview {
  build() {
    TimelineList({ viewState: ViewState.Success, rows: savingRows, canWrite: true })
      .height(200)
  }
}

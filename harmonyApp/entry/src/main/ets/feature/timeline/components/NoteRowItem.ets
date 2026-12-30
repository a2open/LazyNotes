import { UserAvatar } from '../../../ui/component/UserAvatar';
import type { NoteRow, NoteTag } from '../../../../cpp/types/libkn/ffi_export';
import { parseSaveStatus, SaveStatus } from '../../../core/generated/SharedEnums';
import { sampleRows, savingRows } from '../TimelinePreviewFixtures';
import { NoteRowInteraction } from './NoteRowInteraction';
import { NoteBubbleTags } from './NoteBubbleTags';

/** 展示时间、正文、标签、保存状态和头像。 */
@ComponentV2
export struct NoteRowItem {
  @Require @Param note: NoteRow;
  @Param editing: boolean = false;
  @Param canWrite: boolean = false;
  /** 菜单关闭后请求编辑当前笔记。 */
  @Event onRequestEdit: (id: string) => void;
  /** 菜单关闭后请求删除当前笔记。 */
  @Event onDeleteNote: (id: string) => void;
  /** 菜单和错误图标共用当前笔记的重试入口。 */
  @Event onRetrySave: (id: string) => void;

  // 共享行不可变。缓存被多处使用的原生属性，行替换时由 ArkUI 重新计算。
  @Computed
  get body(): string {
    return this.note.body;
  }

  @Computed
  get timeLabel(): string {
    return this.note.timeLabel ?? '';
  }

  @Computed
  get status(): SaveStatus {
    return parseSaveStatus(this.note.saveStatus);
  }

  @Computed
  get tagNames(): string[] {
    return this.note.tags.map((tag: NoteTag): string => tag.name);
  }

  @Builder
  bubble() {
    NoteRowInteraction({
      body: this.body,
      status: this.status,
      canShowMenu: this.note.canShowMenu,
      editing: this.editing,
      canWrite: this.canWrite,
      onRequestEdit: () => this.onRequestEdit(this.note.id),
      onDeleteNote: () => this.onDeleteNote(this.note.id),
      onRetrySave: () => this.onRetrySave(this.note.id)
    }) {
      Column({ space: 6 }) {
        Text(this.body)
          .fontSize(16)
          .lineHeight(23)
          .fontColor('#111111')
          .wordBreak(WordBreak.BREAK_WORD)
        if (this.tagNames.length > 0) {
          NoteBubbleTags({ tags: this.tagNames })
        }
      }
      .alignItems(HorizontalAlign.Start)
      .constraintSize({ maxWidth: 290 })
      .padding(
        {
          left: 12,
          right: 12,
          top: 9,
          bottom: 9
        })
      .backgroundColor($r('app.color.bubble'))
      .borderRadius(6)

      Polygon()
        .width(10)
        .height(10)
        .points([[0, 0], [10, 5], [0, 10]])
        .fill($r('app.color.bubble'))
        .offset({ x: 4, y: 14 })
    }
  }

  @Builder
  saveStatus() {
    if (this.status === SaveStatus.Failed) {
      Button({ type: ButtonType.Circle }) {
        Image($r('app.media.note_retry_error'))
          .width(21)
          .height(21)
      }
      .width(48)
      .height(48)
      .backgroundColor(Color.Transparent)
      .accessibilityText('保存失败，点击重试')
      .enabled(this.canWrite)
      .onClick(() => this.onRetrySave(this.note.id))
    } else if (this.status === SaveStatus.Saving) {
      LoadingProgress()
        .width(17)
        .height(17)
        .color($r('app.color.muted'))
        .margin(15.5)
        .accessibilityText('保存中')
    }
  }

  build() {
    Column() {
      if (this.timeLabel) {
        Text(this.timeLabel)
          .fontSize(12)
          .lineHeight(16)
          .fontColor($r('app.color.muted'))
          .width('100%')
          .textAlign(TextAlign.Center)
          .padding({ top: 14, bottom: 8 })
      }
      Row() {
        Row() {
          this.saveStatus()
          this.bubble()
        }
        .layoutWeight(1)
        .justifyContent(FlexAlign.End)
        .alignItems(VerticalAlign.Top)

        UserAvatar()
          .margin({ left: 11 })
      }
      .width('100%')
      .alignItems(VerticalAlign.Top)
      .padding({ top: 7, bottom: 7 })
    }
    .width('100%')
  }
}

@Preview({ title: '编辑高亮与长按菜单', colorMode: 'light' })
@ComponentV2
struct NoteRowLightPreview {
  build() {
    Column() {
      NoteRowItem({ note: sampleRows[0], editing: true, canWrite: true })
      NoteRowItem({ note: sampleRows[1], canWrite: true })
    }
    .padding(13)
    .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '失败重试与保存中', colorMode: 'dark' })
@ComponentV2
struct NoteRowDarkPreview {
  build() {
    Column() {
      NoteRowItem({ note: savingRows[0], canWrite: true })
      NoteRowItem({ note: savingRows[2] })
    }
    .padding(13)
    .backgroundColor($r('app.color.background'))
  }
}

import { UserAvatar } from '../../../ui/component/UserAvatar';
import type { NoteRow, NoteTag } from '../../../../cpp/types/libkn/ffi_export';
import { parseSaveStatus, SaveStatus } from '../../../core/generated/SharedEnums';
import { sampleRows, savingRows } from '../TimelinePreviewFixtures';
import { NoteRowInteraction } from './NoteRowInteraction';
import { NoteBubbleTags } from './NoteBubbleTags';

/** 笔记气泡与头像、重试按钮分别响应手势。 */
@ComponentV2
export struct NoteRowItem {
  /** 当前身份的头像，未设置时使用内置人像。 */
  @Param avatarPath: string | undefined = undefined;
  @Require @Param note: NoteRow;
  @Param editing: boolean = false;
  /** 搜索定位的临时高亮，不改变编辑状态。 */
  @Param isHighlighted: boolean = false;
  /** 控制菜单写操作和本地保存重试，不限制云端同步重试。 */
  @Param canWrite: boolean = false;
  /** 仅已入库标签可按 ID 检索。 */
  @Event onTagClick: (id: string) => void;
  /** 点击头像进入个人主页，独立于气泡长按菜单。 */
  @Event onAvatarClick: () => void;
  @Event onRequestEdit: (id: string) => void;
  @Event onEditTags: (id: string) => void;
  @Event onDeleteNote: (id: string) => void;
  /** 菜单与错误图标均按笔记 ID 重试本地保存。 */
  @Event onRetrySave: (id: string) => void;
  /** 点击同步失败图标时重试当前账号的同步。 */
  @Event onRetrySync: () => void;

  @Computed
  get status(): SaveStatus {
    return parseSaveStatus(this.note.saveStatus);
  }

  @Computed
  get tags(): NoteTag[] {
    return this.note.tags;
  }

  @Builder
  bubble() {
    NoteRowInteraction({
      body: this.note.body,
      status: this.status,
      syncFailed: this.note.syncFailed,
      canShowMenu: this.note.canShowMenu,
      showHighlight: this.editing || this.isHighlighted,
      canWrite: this.canWrite,
      canEditTags: this.note.canEditTags,
      onRequestEdit: () => this.onRequestEdit(this.note.id),
      onEditTags: () => this.onEditTags(this.note.id),
      onDeleteNote: () => this.onDeleteNote(this.note.id),
      onRetrySave: () => this.onRetrySave(this.note.id)
    }) {
      Column({ space: 6 }) {
        Text(this.note.body)
          .fontSize(16)
          .lineHeight(23)
          .fontColor('#111111')
          .wordBreak(WordBreak.BREAK_WORD)
        if (this.tags.length > 0) {
          NoteBubbleTags({ tags: this.tags, onTagClick: this.onTagClick })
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
    if (this.note.syncFailed) {
      Button({ type: ButtonType.Circle }) {
        Image($r('app.media.note_sync_error'))
          .width(21)
          .height(21)
      }
      .width(48)
      .height(48)
      .backgroundColor(Color.Transparent)
      .accessibilityText('同步失败，点击重试')
      .onClick(() => this.onRetrySync())
    } else if (this.status === SaveStatus.Failed) {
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
      if (this.note.timeLabel) {
        Text(this.note.timeLabel)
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

        Button({ type: ButtonType.Normal }) {
          UserAvatar({ avatarPath: this.avatarPath })
        }
        .width(39)
        .height(39)
        .padding(0)
        .borderRadius(6)
        .backgroundColor(Color.Transparent)
        .margin({ left: 11 })
        .accessibilityText('个人主页')
        .onClick(this.onAvatarClick)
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

@Preview({ title: '本地失败、同步失败与保存中', colorMode: 'dark' })
@ComponentV2
struct NoteRowDarkPreview {
  build() {
    Column() {
      NoteRowItem({ note: savingRows[0], canWrite: true })
      NoteRowItem({ note: savingRows[1], canWrite: true })
      NoteRowItem({ note: savingRows[2] })
    }
    .padding(13)
    .backgroundColor($r('app.color.background'))
  }
}

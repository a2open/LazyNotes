/** 长按气泡显示操作菜单。 */
@ComponentV2
export struct NoteBubbleMenu {
  /** 仅已保存且可写的笔记可显示「标签」入口。 */
  @Param canEditTags: boolean = false;
  @Event onEditTags: () => void;
  /** 本地保存失败时用「重试」替代「编辑」。 */
  @Param failed: boolean = false;
  /** 为 false 时仅保留「复制」。 */
  @Param canWrite: boolean = false;
  @Event onCopy: () => void;
  /** 已保存时编辑，失败时重试保存。 */
  @Event onEditOrRetry: () => void;
  @Event onDelete: () => void;

  @Builder
  menuAction(label: string, icon: Resource, action: () => void) {
    Button({ type: ButtonType.Normal }) {
      Column({ space: 5 }) {
        Image(icon)
          .fillColor(Color.White)
          .width(16)
          .height(16)
        Text(label)
          .fontSize(12)
          .fontColor(Color.White)
      }
    }
    .width(60)
    .height(54)
    .borderRadius(6)
    .backgroundColor(Color.Transparent)
    .accessibilityText(label)
    .onClick(action)
  }

  build() {
    Row({ space: 2 }) {
      this.menuAction('复制', $r('app.media.note_copy'), this.onCopy)
      if (this.canWrite) {
        if (this.failed) {
          this.menuAction('重试', $r('app.media.note_retry'), this.onEditOrRetry)
        } else {
          this.menuAction('编辑', $r('app.media.note_edit'), this.onEditOrRetry)
          if (this.canEditTags) {
            this.menuAction('标签', $r('app.media.tag'), this.onEditTags)
          }
        }
        this.menuAction('删除', $r('app.media.note_delete'), this.onDelete)
      }
    }
    .padding({
      left: 6,
      right: 6,
      top: 4,
      bottom: 4
    })
    .borderRadius(8)
    .backgroundColor($r('app.color.menu'))
  }
}

@Preview({ title: '普通菜单', colorMode: 'light' })
@ComponentV2
struct SavedMenuPreview {
  build() {
    NoteBubbleMenu({ canWrite: true, canEditTags: true })
  }
}

@Preview({ title: '失败与只读', colorMode: 'dark' })
@ComponentV2
struct FailedMenuPreview {
  build() {
    Column({ space: 12 }) {
      NoteBubbleMenu({ canWrite: true, failed: true })
      NoteBubbleMenu()
    }
  }
}

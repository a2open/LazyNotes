import { TimelineDraft } from '../TimelineDraft';

/** 输入区只在编辑写入或确认期间锁定，连续发送时允许准备下一条。 */
@ComponentV2
export struct TimelineComposer {
  /** 只观察草稿，空串显示占位文案。输入由 onChange 上报，组件不改写草稿。 */
  @Require @Param draft: TimelineDraft;
  /** 共享层写入权限已包含编辑写入和确认期间的限制；默认 false 时禁用提交按钮。 */
  @Param canSave: boolean = false;
  /** 锁定期间不可更改正文或取消编辑。 */
  @Param locked: boolean = false;
  /** 编辑模式显示取消入口和保存按钮。 */
  @Param editing: boolean = false;
  /** 上报原始文本，保留输入法组合、空白与换行。 */
  @Event onChange: (text: string) => void;
  /** 请求发送或保存当前草稿。 */
  @Event onSubmit: () => void;
  /** 退出编辑，不恢复先前已放弃的草稿。 */
  @Event onCancelEdit: () => void;
  private readonly inputId: string = 'timelineDraft';
  /** 独立管理输入框文本与光标位置，不与焦点请求耦合。 */
  private readonly textAreaController: TextAreaController = new TextAreaController();

  @Monitor('draft.focusToken')
  onFocusTokenChange(): void {
    if (this.draft.focusToken === 0) {
      return;
    }
    // 回填回调早于编辑状态同步到原生节点与确认框退场，延至下一帧再请求聚焦并定位光标。
    this.getUIContext()
      .postFrameCallback({
        onIdle: () => {
        },
        onFrame: () => {
          if (this.locked) {
            return;
          }
          try {
            this.getUIContext()
              .getFocusController()
              .requestFocus(this.inputId);
          } catch {
            // 节点暂不可聚焦时等待用户手动点击输入。
            return;
          }
          this.textAreaController.caretPosition(this.draft.text.length);
        }
      });
  }

  @Builder
  composerEditingBar() {
    Row() {
      Text('正在编辑')
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor($r('app.color.highlight'))
      Blank()
      Button('取消', { type: ButtonType.Normal })
        .height(32)
        .padding({ left: 6, right: 6 })
        .fontSize(13)
        .backgroundColor(Color.Transparent)
        .fontColor($r('app.color.muted'))
        .enabled(!this.locked)
        .onClick(this.onCancelEdit)
    }
    .width('100%')
    .padding({ left: 14, right: 14 })
  }

  build() {
    Column() {
      Divider()
        .strokeWidth(0.5)
        .color($r('app.color.divider'))
      if (this.editing) {
        this.composerEditingBar()
      } else if (this.draft.feedback.tagsOnly) {
        Text('仅标签无法发送，请补充正文')
          .fontSize(12)
          .fontColor($r('app.color.muted'))
          .padding({
            top: 5,
            left: 14,
            right: 14,
            bottom: 5
          })
      }
      ComposerCounter({
        counter: this.draft.feedback.counter,
        warning: this.draft.feedback.warning
      })
      Row({ space: 10 }) {
        TextArea({
          text: this.draft.text,
          placeholder: '记下此刻…',
          controller: this.textAreaController
        })
          .id(this.inputId)
          .layoutWeight(1)
          .fontSize(16)
          .lineHeight(22)
          .fontColor($r('app.color.ink'))
          .placeholderColor($r('app.color.muted'))
          .backgroundColor($r('app.color.field'))
          .borderRadius(7)
          .enabled(!this.locked)
          .padding({
            left: 11,
            right: 11,
            top: 9,
            bottom: 9
          })
          .constraintSize({ minHeight: 40, maxHeight: 124 })
          .onChange(this.onChange)
        if (this.draft.feedback.showSubmit) {
          Button(this.editing ? '保存' : '发送', { type: ButtonType.Normal })
            .height(40)
            .borderRadius(7)
            .padding({ left: 14, right: 14 })
            .fontSize(15)
            .fontColor(Color.White)
            .backgroundColor($r('app.color.primary'))
            .enabled(this.canSave && this.draft.feedback.canSubmit)
            .onClick(this.onSubmit)
        }
      }
      .width('100%')
      .alignItems(VerticalAlign.Bottom)
      .padding({
        top: 9,
        bottom: 9,
        left: 12,
        right: 12
      })
    }
    .width('100%')
    .alignItems(HorizontalAlign.Start)
    .backgroundColor($r('app.color.surface'))
  }
}

@ComponentV2
struct ComposerCounter {
  @Require @Param counter: string | null;
  @Require @Param warning: boolean;

  build() {
    if (this.counter) {
      Text(this.counter)
        .fontSize(12)
        .fontColor(this.warning ? $r('app.color.error') : $r('app.color.muted'))
        .padding({ top: 5, left: 14, right: 14 })
    }
  }
}

@Preview({ title: '仅标签', colorMode: 'light' })
@ComponentV2
struct TagsOnlyPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('#散步', {
    showSubmit: true,
    canSubmit: false,
    tagsOnly: true,
    warning: false,
    counter: null
  });

  build() {
    TimelineComposer({ draft: this.draft })
  }
}

@Preview({ title: '标签达到上限', colorMode: 'light' })
@ComponentV2
struct TagLimitReachedPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('正文 #1 #2 #3 #4 #5 #6 #7 #8 #9', {
    showSubmit: true,
    canSubmit: true,
    tagsOnly: false,
    warning: false,
    counter: '标签 9/9'
  });

  build() {
    TimelineComposer({ draft: this.draft })
  }
}

@Preview({ title: '正文超限', colorMode: 'dark' })
@ComponentV2
struct ComposerLimitPreview {
  private readonly draft: TimelineDraft = new TimelineDraft('字'.repeat(1001), {
    showSubmit: true,
    canSubmit: false,
    tagsOnly: false,
    warning: true,
    counter: '1001/1000 字，超出 1 字'
  });

  build() {
    TimelineComposer({ draft: this.draft })
  }
}

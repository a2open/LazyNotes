import { TimelineDraft } from '../TimelineDraft';
import { TimelineInput } from '../TimelineModels';

/** 输入区只在编辑写入或确认期间锁定，连续发送时允许准备下一条。 */
@Component
export struct TimelineComposer {
  /** 只观察草稿，空串显示占位文案。输入由 onChange 上报，组件不改写草稿。 */
  @ObjectLink @Watch('tryFocusEditor') draft: TimelineInput;
  /** 页面允许写入时再根据共享校验启用按钮。 */
  @Prop canSave: boolean = false;
  /** 锁定期间不可更改正文或取消编辑。 */
  @Prop @Watch('tryFocusEditor') locked: boolean = false;
  /** 空串为新建，非空为正在编辑的笔记 ID。 */
  @Prop @Watch('tryFocusEditor') editingId: string = '';
  /** 上报原始文本，保留输入法组合、空白与换行。 */
  onChange: (text: string) => void = () => {};
  /** 请求发送或保存当前草稿。 */
  onSubmit: () => void = () => {};
  /** 退出编辑，不恢复先前已放弃的草稿。 */
  onCancelEdit: () => void = () => {};
  /** 消费编辑回填聚焦请求后回执清除标记。 */
  onAcknowledgeEditFocus: () => void = () => {};

  private tryFocusEditor(): void {
    if (!this.draft.editFocusRequested || !this.editingId || this.locked) return;
    this.onAcknowledgeEditFocus();
    // 等待菜单或确认框退场、输入框解锁后再请求焦点。
    this.getUIContext().postFrameCallback({
      onIdle: () => {},
      onFrame: () => {
        if (this.editingId && !this.locked) {
          this.getUIContext().getFocusController().requestFocus('timelineDraft');
        }
      }
    });
  }

  @Builder
  composerEditingBar() {
    Row() {
      Text('正在编辑').fontSize(13).fontWeight(FontWeight.Medium).fontColor($r('app.color.highlight'))
      Blank()
      Button('取消', { type: ButtonType.Normal }).height(32).padding({ left: 6, right: 6 })
        .fontSize(13).backgroundColor(Color.Transparent).fontColor($r('app.color.muted'))
        .enabled(!this.locked).onClick(this.onCancelEdit)
    }.width('100%').padding({ left: 14, right: 14 })
  }

  build() {
    Column() {
      Divider().strokeWidth(0.5).color($r('app.color.divider'))
      if (this.editingId) {
        this.composerEditingBar()
      } else if (this.draft.feedback.tagsOnly) {
        Text('仅标签无法发送，请补充正文').fontSize(12).fontColor($r('app.color.muted'))
          .padding({ top: 5, left: 14, right: 14, bottom: 5 })
      }
      if (this.draft.feedback.counter) {
        Text(this.draft.feedback.counter).fontSize(12)
          .fontColor(this.draft.feedback.warning ? $r('app.color.error') : $r('app.color.muted'))
          .padding({ top: 5, left: 14, right: 14 })
      }
      Row({ space: 10 }) {
        TextArea({ text: this.draft.text, placeholder: '记下此刻…' })
          .id('timelineDraft').layoutWeight(1).fontSize(16).lineHeight(22)
          .fontColor($r('app.color.ink')).placeholderColor($r('app.color.muted'))
          .backgroundColor($r('app.color.field')).borderRadius(7).enabled(!this.locked)
          .padding({ left: 11, right: 11, top: 9, bottom: 9 })
          .constraintSize({ minHeight: 40, maxHeight: 124 }).onChange(this.onChange)
        if (this.draft.feedback.showSubmit) {
          Button(this.editingId ? '保存' : '发送', { type: ButtonType.Normal })
            .height(40).borderRadius(7).padding({ left: 14, right: 14 })
            .fontSize(15).fontColor(Color.White).backgroundColor($r('app.color.primary'))
            .enabled(this.canSave && this.draft.feedback.canSubmit && !this.locked).onClick(this.onSubmit)
        }
      }.width('100%').alignItems(VerticalAlign.Bottom)
      .padding({ top: 9, bottom: 9, left: 12, right: 12 })
    }.width('100%').alignItems(HorizontalAlign.Start).backgroundColor($r('app.color.surface'))
    .onAppear(() => this.tryFocusEditor())
  }
}

@Preview({ title: '仅标签', colorMode: 'light' })
@Component
struct TagsOnlyPreview {
  @State private draft: TimelineDraft = new TimelineDraft('#散步', {
    showSubmit: true, canSubmit: false, tagsOnly: true, warning: false, counter: ''
  });

  build() {
    TimelineComposer({ draft: this.draft })
  }
}

@Preview({ title: '标签达到上限', colorMode: 'light' })
@Component
struct TagLimitReachedPreview {
  @State private draft: TimelineDraft = new TimelineDraft('正文 #1 #2 #3 #4 #5 #6 #7 #8 #9', {
    showSubmit: true, canSubmit: true, tagsOnly: false, warning: false, counter: '标签 9/9'
  });

  build() {
    TimelineComposer({ draft: this.draft })
  }
}

@Preview({ title: '正文超限', colorMode: 'dark' })
@Component
struct ComposerLimitPreview {
  @State private draft: TimelineDraft = new TimelineDraft('字'.repeat(1001), {
    showSubmit: true, canSubmit: false, tagsOnly: false, warning: true, counter: '1001/1000 字，超出 1 字'
  });

  build() {
    TimelineComposer({ draft: this.draft })
  }
}

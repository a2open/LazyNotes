/** 多行输入保持原文，提交资格和标签提取统一交给共享层。 */
@Component
export struct TimelineComposer {
  @Prop draft: string = '';
  @Prop canSave: boolean = false;
  onChange: (text: string) => void = () => {};
  onSave: () => void = () => {};

  build() {
    Row({ space: 12 }) {
      TextArea({ text: this.draft, placeholder: '写一条笔记…' })
        .layoutWeight(1).fontSize(17).fontColor($r('app.color.ink'))
        .backgroundColor($r('app.color.background')).borderRadius(12)
        .constraintSize({ minHeight: 48, maxHeight: 132 }).onChange(this.onChange)
      Button('保存', { type: ButtonType.Normal })
        .height(48).borderRadius(12).fontColor(Color.White).backgroundColor('#147A49')
        .enabled(this.canSave && this.draft.length > 0).onClick(this.onSave)
    }
    .width('100%').alignItems(VerticalAlign.Bottom).padding(12)
  }
}

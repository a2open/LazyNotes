/** 日期和标签共用的单行快捷选项，读屏保留完整名称。 */
@ComponentV2
export struct SearchFilterChip {
  /** 选项文案，视觉截断时读屏仍读取全文。 */
  @Require @Param label: string;
  /** 默认未选中，同时控制高亮与读屏选中状态。 */
  @Param selected: boolean = false;
  /** 点击或读屏激活选项时通知上层。 */
  @Event onSelect: () => void;

  build() {
    Text(this.label)
      .fontSize(14)
      .fontColor(this.selected ? $r('app.color.link') : $r('app.color.ink'))
      .maxLines(1)
      .textOverflow({ overflow: TextOverflow.Ellipsis })
      .padding({ left: 11, right: 11, top: 6, bottom: 6 })
      .constraintSize({ minHeight: 34, maxWidth: 234 })
      .borderRadius(7)
      .backgroundColor(this.selected ? $r('app.color.chip_background') : $r('app.color.field'))
      .border({ width: 1, color: this.selected ? $r('app.color.link') : Color.Transparent, radius: 7 })
      .accessibilityRole(AccessibilityRoleType.BUTTON)
      .accessibilitySelected(this.selected)
      .accessibilityText(this.label)
      .onClick(this.onSelect)
  }
}

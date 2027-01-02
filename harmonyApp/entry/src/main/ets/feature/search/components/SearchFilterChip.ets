/** 日期和标签共用的单行快捷选项，读屏保留完整名称并区分单选与多选语义。 */
@ComponentV2
export struct SearchFilterChip {
  /** 选项文案，视觉截断时读屏仍读取全文。 */
  @Require @Param label: string;
  /** 默认未选中，同时控制高亮与读屏状态。 */
  @Param selected: boolean = false;
  /** 默认按单选按钮（accessibilitySelected）播报；为 true 时按多选复选框（CHECKBOX + accessibilityChecked）播报。 */
  @Param multiSelect: boolean = false;
  /** 点击或读屏激活选项时通知上层。 */
  @Event onSelect: () => void;

  build() {
    if (this.multiSelect) {
      Text(this.label)
        .filterChipStyle(this.selected)
        .accessibilityRole(AccessibilityRoleType.CHECKBOX)
        .accessibilityChecked(this.selected)
        .accessibilityText(this.label)
        .onClick(this.onSelect)
    } else {
      Text(this.label)
        .filterChipStyle(this.selected)
        .accessibilityRole(AccessibilityRoleType.BUTTON)
        .accessibilitySelected(this.selected)
        .accessibilityText(this.label)
        .onClick(this.onSelect)
    }
  }
}

@Extend(Text)
function filterChipStyle(selected: boolean) {
  .fontSize(14)
  .fontColor(selected ? $r('app.color.link') : $r('app.color.ink'))
  .maxLines(1)
  .textOverflow({ overflow: TextOverflow.Ellipsis })
  .padding({
    left: 11,
    right: 11,
    top: 6,
    bottom: 6
  })
  .constraintSize({ minHeight: 34, maxWidth: 234 })
  .borderRadius(7)
  .backgroundColor(selected ? $r('app.color.chip_background') : $r('app.color.field'))
  .border({ width: 1, color: selected ? $r('app.color.link') : Color.Transparent, radius: 7 })
}

@Preview({ title: '筛选项 · 浅色', colorMode: 'light' })
@ComponentV2
struct SearchFilterChipLightPreview {
  build() {
    Row({ space: 8 }) {
      SearchFilterChip({ label: '近 7 天', selected: true })
      SearchFilterChip({ label: '今天', selected: false })
      SearchFilterChip({ label: '#工作', selected: true, multiSelect: true })
      SearchFilterChip({ label: '#灵感', selected: false, multiSelect: true })
    }
    .padding(16)
    .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '筛选项 · 深色', colorMode: 'dark' })
@ComponentV2
struct SearchFilterChipDarkPreview {
  build() {
    Row({ space: 8 }) {
      SearchFilterChip({ label: '全部日期', selected: true })
      SearchFilterChip({ label: '未分类', selected: false, multiSelect: true })
      SearchFilterChip({ label: '#阅读', selected: true, multiSelect: true })
    }
    .padding(16)
    .backgroundColor($r('app.color.background'))
  }
}

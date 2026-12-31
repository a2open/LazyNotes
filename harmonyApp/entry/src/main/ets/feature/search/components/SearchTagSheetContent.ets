import type { TagItem } from '../../../../cpp/types/libkn/ffi_export';

/** 全部标签面板允许长名称折行，选择立即生效，完成仅收起面板。 */
@ComponentV2
export struct SearchTagSheetContent {
  /** 按展示顺序排列的候选标签，空数组只保留未分类入口。 */
  @Require @Param availableTags: TagItem[];
  /** 已选 ID 集合，同时决定计数和复选框读屏状态。 */
  @Require @Param selected: Set<string>;
  /** 选中后仅查无标签笔记，与具名标签互斥。 */
  @Require @Param untagged: boolean;
  /** 按稳定 ID 切换选择，同时退出未分类。 */
  @Event onToggleTag: (id: string) => void;
  /** 切换未分类并清空具名标签选择。 */
  @Event onToggleUntagged: () => void;
  /** 点击完成时收起面板，已生效的条件保持不变。 */
  @Event onDone: () => void;

  build() {
    Column() {
      Row() {
        Text(`全部标签（已选 ${this.selected.size}）`)
          .fontSize(17)
          .fontWeight(FontWeight.Medium)
          .fontColor($r('app.color.ink'))
        Blank()
        Button('完成')
          .height(48)
          .fontColor($r('app.color.link'))
          .backgroundColor(Color.Transparent)
          .onClick(this.onDone)
      }
      .width('100%')

      List() {
        ListItem() {
          SearchTagOption({ label: '未分类', checked: this.untagged, onToggle: this.onToggleUntagged })
        }

        Repeat<TagItem>(this.availableTags)
          .each((item: RepeatItem<TagItem>) => {
            ListItem() {
              SearchTagOption({
                label: '#' + item.item.name,
                checked: this.selected.has(item.item.id),
                onToggle: () => this.onToggleTag(item.item.id)
              })
            }
          })
          .key((tag: TagItem): string => tag.id)
          .virtualScroll()
      }
      .layoutWeight(1)
      .width('100%')
    }
    .padding({ left: 16, right: 16, bottom: 16 })
    .height('100%')
    .backgroundColor($r('app.color.field'))
  }
}

/** 面板展开期间选择仍会变化，通过响应式参数同步外观与读屏状态。 */
@ComponentV2
struct SearchTagOption {
  /** 展示和读屏共用的完整标签名称。 */
  @Require @Param label: string;
  /** 选中时显示描边，并向读屏报告复选框状态。 */
  @Require @Param checked: boolean;
  /** 点击或读屏激活时切换当前选项。 */
  @Event onToggle: () => void;

  build() {
    Row() {
      Text(this.label)
        .fontSize(14)
        .fontColor(this.checked ? $r('app.color.link') : $r('app.color.ink'))
        .wordBreak(WordBreak.BREAK_ALL)
        .padding(
          {
            left: 11,
            right: 11,
            top: 6,
            bottom: 6
          })
        .borderRadius(7)
        .backgroundColor(this.checked ? $r('app.color.chip_background') : $r('app.color.background'))
        .border({ width: 1, color: this.checked ? $r('app.color.link') : Color.Transparent, radius: 7 })
    }
    .constraintSize({ minHeight: 48 })
    .accessibilityGroup(true)
    .accessibilityRole(AccessibilityRoleType.CHECKBOX)
    .accessibilityChecked(this.checked)
    .accessibilityText(this.label)
    .onClick(this.onToggle)
  }
}

const sampleTags: TagItem[] = [
  { id: '1', name: '工作', count: 2 },
  { id: '2', name: '灵感与设计素材收集以及周末摄影计划和城市漫步路线', count: 1 }
];

@Preview({ title: '全部标签 · 长名称多选', colorMode: 'light' })
@ComponentV2
struct SearchTagSheetLightPreview {
  build() {
    SearchTagSheetContent({ availableTags: sampleTags, selected: new Set(['1', '2']), untagged: false })
  }
}

@Preview({ title: '全部标签 · 未分类', colorMode: 'dark' })
@ComponentV2
struct SearchTagSheetDarkPreview {
  build() {
    SearchTagSheetContent({ availableTags: sampleTags, selected: new Set<string>(), untagged: true })
  }
}

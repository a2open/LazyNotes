import type { TagItem } from '../../../../cpp/types/libkn/ffi_export';
import { SearchFilterChip } from './SearchFilterChip';
import { SearchTagSheetContent } from './SearchTagSheetContent';

/** 快捷标签与全部标签面板共享选择，面板内的修改立即生效。 */
@ComponentV2
export struct SearchTagFilters {
  /** 按展示顺序排列的候选标签，空数组只保留未分类入口。 */
  @Require @Param availableTags: TagItem[];
  /** 参与交集的标签 ID，空数组表示未选择具名标签。 */
  @Require @Param selectedIds: string[];
  /** 未分类与具名标签互斥，切换时清空另一项。 */
  @Require @Param untagged: boolean;
  @Event onToggleTag: (id: string) => void;
  @Event onToggleUntagged: () => void;
  @Local private showAll: boolean = false;

  @Computed
  get selected(): Set<string> {
    return new Set(this.selectedIds);
  }

  @Builder
  private untaggedChip() {
    SearchFilterChip({
      label: '未分类',
      selected: this.untagged,
      multiSelect: true,
      onSelect: () => {
        this.getUIContext()
          .getFocusController()
          .clearFocus();
        this.onToggleUntagged();
      }
    })
  }

  @Builder
  private tagList() {
    List({ space: 7 }) {
      Repeat<TagItem>(this.availableTags)
        .each((item: RepeatItem<TagItem>) => {
          ListItem() {
            SearchFilterChip({
              label: '#' + item.item.name,
              selected: this.selected.has(item.item.id),
              multiSelect: true,
              onSelect: () => {
                this.getUIContext()
                  .getFocusController()
                  .clearFocus();
                this.onToggleTag(item.item.id);
              }
            })
          }
        })
        .key((tag: TagItem): string => tag.id)
        .virtualScroll()
    }
    .listDirection(Axis.Horizontal)
    .scrollBar(BarState.Off)
    .height(38)
    .width('100%')
  }

  @Builder
  private allTags() {
    SearchTagSheetContent({
      availableTags: this.availableTags,
      selected: this.selected,
      untagged: this.untagged,
      onToggleTag: this.onToggleTag,
      onToggleUntagged: this.onToggleUntagged,
      onDone: () => this.showAll = false
    })
  }

  build() {
    Column({ space: 10 }) {
      Row() {
        this.untaggedChip()
        Blank()
        if (this.availableTags.length > 0) {
          Button(`全部标签（已选 ${this.selectedIds.length}）`)
            .height(36)
            .fontSize(14)
            .padding(0)
            .backgroundColor(Color.Transparent)
            .fontColor($r('app.color.link'))
            .onClick(() => {
              this.getUIContext()
                .getFocusController()
                .clearFocus();
              this.showAll = true;
            })
        }
      }
      .width('100%')

      if (this.availableTags.length > 0) {
        this.tagList()
      }
    }
    .bindSheet(this.showAll, this.allTags(), {
      height: SheetSize.MEDIUM,
      showClose: false,
      backgroundColor: $r('app.color.field'),
      onDisappear: () => this.showAll = false
    })
  }
}

@Preview({ title: '标签交集 · 浅色', colorMode: 'light' })
@ComponentV2
struct SearchTagFiltersPreview {
  build() {
    SearchTagFilters({
      availableTags: [{ id: '1', name: '工作', count: 2 }, { id: '2', name: '灵感', count: 1 }],
      selectedIds: ['1', '2'],
      untagged: false
    })
      .padding(16)
      .backgroundColor($r('app.color.background'))
  }
}

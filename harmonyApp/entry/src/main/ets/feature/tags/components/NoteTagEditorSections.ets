import { LengthMetrics } from '@kit.ArkUI';
import type { NoteTag, TagItem } from '../../../../cpp/types/libkn/ffi_export';
import { ViewState } from '../../../core/generated/SharedEnums';
import { StateLayout, StateLoadingView } from '../../../ui/layout/StateLayout';

/** 输入行保留尚未点击添加的文本。 */
@ComponentV2
export struct NoteTagInputRow {
  /** 是否允许编辑；加载、失败、写入、保存完成或笔记缺失时禁用。 */
  @Param canEdit: boolean = true;
  /** 返回 true 时清空输入框，包括复用已有标签或名称重复的情况。 */
  @Event onAddNewTag: (name: string) => boolean = () => false;
  @Local private name: string = '';

  private submit(): void {
    if (this.canEdit && this.name.trim().length > 0 && this.onAddNewTag(this.name)) {
      this.name = '';
    }
  }

  build() {
    Row({ space: 8 }) {
      TextInput({ text: this.name, placeholder: '输入新标签' })
        .layoutWeight(1)
        .height(56)
        .fontSize(15)
        .fontColor($r('app.color.ink'))
        .placeholderColor($r('app.color.muted'))
        .backgroundColor($r('app.color.field'))
        .borderRadius(8)
        .enabled(this.canEdit)
        .enterKeyType(EnterKeyType.Done)
        .onChange((value: string) => {
          this.name = value;
        })
        .onSubmit(() => this.submit())
      Button('添加', { type: ButtonType.Normal })
        .height(56)
        .padding({ left: 16, right: 16 })
        .fontSize(15)
        .fontWeight(FontWeight.Medium)
        .fontColor(Color.White)
        .backgroundColor($r('app.color.primary'))
        .borderRadius(8)
        .enabled(this.canEdit && this.name.trim().length > 0)
        .onClick(() => this.submit())
    }
    .width('100%')
    .alignItems(VerticalAlign.Center)
  }
}

/** 已有标签按 ID 多选，待新建标签按名称移除。 */
@ComponentV2
export struct NoteTagSelectionSection {
  @Require @Param viewState: ViewState;
  /** id 为 null 的选中项表示待新建标签。 */
  @Require @Param selected: NoteTag[];
  @Require @Param available: TagItem[];
  /** 写入及退场期间禁止勾选或移除标签。 */
  @Param canEdit: boolean = true;
  /** 目标笔记已不存在时隐藏标签区块，仅保留上方错误提示。 */
  @Param missingNote: boolean = false;
  @Event onToggleTag: (id: string) => void;
  @Event onRemoveNewTag: (name: string) => void;
  @Event onRetryRead: () => void;

  @Computed
  get pending(): NoteTag[] {
    return this.selected.filter((tag: NoteTag): boolean => tag.id === null);
  }

  @Computed
  get selectedIds(): Set<string> {
    const ids = new Set<string>();
    this.selected.forEach((tag: NoteTag) => {
      if (tag.id !== null) {
        ids.add(tag.id);
      }
    });
    return ids;
  }

  @LocalBuilder
  private loadingView() {
    StateLoadingView()
      .padding({ top: 24, bottom: 24 })
  }

  @LocalBuilder
  private failureView() {
    Row({ space: 6 }) {
      Text('标签加载失败')
        .fontSize(14)
        .fontColor($r('app.color.error'))
      Button('重试', { type: ButtonType.Normal })
        .height(44)
        .padding({ left: 10, right: 10 })
        .fontSize(14)
        .fontWeight(FontWeight.Medium)
        .backgroundColor(Color.Transparent)
        .fontColor($r('app.color.link'))
        .onClick(this.onRetryRead)
    }
    .width('100%')
    .justifyContent(FlexAlign.Center)
    .alignItems(VerticalAlign.Center)
    .padding({ top: 16, bottom: 16 })
  }

  @LocalBuilder
  private selectionContent() {
    if (!this.missingNote) {
      Column({ space: 12 }) {
        if (this.pending.length > 0) {
          Text('待新建标签')
            .fontSize(13)
            .fontColor($r('app.color.muted'))
          Flex({ wrap: FlexWrap.Wrap, space: { main: LengthMetrics.vp(8), cross: LengthMetrics.vp(8) } }) {
            Repeat<NoteTag>(this.pending)
              .each((ri: RepeatItem<NoteTag>) => {
                EditorTagChip({
                  name: ri.item.name,
                  selected: true,
                  pending: true,
                  canEdit: this.canEdit,
                  onClickTag: () => this.onRemoveNewTag(ri.item.name)
                })
              })
              .key((tag: NoteTag): string => tag.name)
          }
        }
        Text('可选标签')
          .fontSize(13)
          .fontColor($r('app.color.muted'))
        if (this.available.length === 0) {
          Text('暂无已有标签，可在上方直接输入添加')
            .fontSize(14)
            .fontColor($r('app.color.muted'))
        } else {
          Flex({ wrap: FlexWrap.Wrap, space: { main: LengthMetrics.vp(8), cross: LengthMetrics.vp(8) } }) {
            Repeat<TagItem>(this.available)
              .each((ri: RepeatItem<TagItem>) => {
                EditorTagChip({
                  name: ri.item.name,
                  selected: this.selectedIds.has(ri.item.id),
                  canEdit: this.canEdit,
                  onClickTag: () => this.onToggleTag(ri.item.id)
                })
              })
              .key((tag: TagItem): string => tag.id)
          }
        }
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
    }
  }

  build() {
    StateLayout({
      state: this.viewState,
      fillsAvailableSpace: false,
      loading: this.loadingView,
      failure: this.failureView,
      content: this.selectionContent
    })
  }
}

/** 已有标签按复选框多选，待新建标签保留移除按钮语义；选中态仅改变颜色，避免尾部符号引起折行跳动。 */
@ComponentV2
struct EditorTagChip {
  @Require @Param name: string;
  @Require @Param selected: boolean;
  /** 为 true 时渲染为待新建标签的移除按钮，否则按多选复选框播报。 */
  @Param pending: boolean = false;
  @Param canEdit: boolean = true;
  @Event onClickTag: () => void;

  build() {
    if (this.pending) {
      Button({ type: ButtonType.Normal }) {
        Text('#' + this.name + ' ×')
          .editorTagChipTextStyle(this.selected)
      }
      .editorTagChipStyle(this.selected, this.canEdit)
      .accessibilityRole(AccessibilityRoleType.BUTTON)
      .accessibilityText('移除待新建标签 ' + this.name)
      .onClick(this.onClickTag)
    } else {
      Button({ type: ButtonType.Normal }) {
        Text('#' + this.name)
          .editorTagChipTextStyle(this.selected)
      }
      .editorTagChipStyle(this.selected, this.canEdit)
      .accessibilityRole(AccessibilityRoleType.CHECKBOX)
      .accessibilityChecked(this.selected)
      .accessibilityText('标签 ' + this.name)
      .onClick(this.onClickTag)
    }
  }
}

@Extend(Button)
function editorTagChipStyle(selected: boolean, canEdit: boolean) {
  .constraintSize({ minHeight: 40 })
  .padding({
    left: 12,
    right: 12,
    top: 8,
    bottom: 8
  })
  .backgroundColor(selected ? $r('app.color.link') : $r('app.color.field'))
  .borderRadius(8)
  .enabled(canEdit)
}

@Extend(Text)
function editorTagChipTextStyle(selected: boolean) {
  .fontSize(14)
  .lineHeight(20)
  .fontColor(selected ? $r('app.color.surface') : $r('app.color.ink'))
  .wordBreak(WordBreak.BREAK_ALL)
}

const previewTags: TagItem[] = [
  { id: 'ideas', name: '灵感', count: 3 },
  { id: 'reading', name: '阅读', count: 2 },
  { id: 'travel', name: '旅行', count: 1 },
  { id: 'coffee', name: '咖啡', count: 4 }
];

@Preview({ title: '新标签输入行 · 浅色', colorMode: 'light' })
@ComponentV2
struct InputRowLightPreview {
  build() {
    Column({ space: 12 }) {
      NoteTagInputRow({ canEdit: true })
      NoteTagInputRow({ canEdit: false })
    }
    .padding(16)
    .backgroundColor($r('app.color.surface'))
  }
}

@Preview({ title: '已有标签多选', colorMode: 'light' })
@ComponentV2
struct SelectedTagsPreview {
  build() {
    NoteTagSelectionSection({
      viewState: ViewState.Success,
      selected: [{ id: 'ideas', name: '灵感' }, { id: 'travel', name: '旅行' }],
      available: previewTags
    })
      .padding(16)
      .backgroundColor($r('app.color.surface'))
  }
}

@Preview({ title: '移除待新建标签', colorMode: 'dark' })
@ComponentV2
struct PendingTagsPreview {
  @Local private selected: NoteTag[] = [
    { id: 'reading', name: '阅读' },
    { id: null, name: '周末' },
    { id: null, name: '读书会' }
  ];

  build() {
    NoteTagSelectionSection({
      viewState: ViewState.Success,
      selected: this.selected,
      available: previewTags,
      onRemoveNewTag: (name: string) => {
        this.selected = this.selected.filter((tag: NoteTag): boolean => tag.name !== name);
      }
    })
      .padding(16)
      .backgroundColor($r('app.color.surface'))
  }
}

@Preview({ title: '暂无已有标签', colorMode: 'light' })
@ComponentV2
struct EmptyTagSelectionPreview {
  build() {
    NoteTagSelectionSection({
      viewState: ViewState.Success,
      selected: [],
      available: []
    })
      .padding(16)
      .backgroundColor($r('app.color.surface'))
  }
}

@Preview({ title: '窄屏长标签折行', colorMode: 'light', width: 300 })
@ComponentV2
struct NarrowTagSelectionPreview {
  build() {
    NoteTagSelectionSection({
      viewState: ViewState.Success,
      selected: [{ id: 'coffee', name: '咖啡' }],
      available: [
        { id: 'journal', name: '周末骑行路线与沿途咖啡店探访记录和摄影灵感', count: 2 },
        ...previewTags
      ]
    })
      .padding(16)
      .backgroundColor($r('app.color.surface'))
  }
}

import type { NoteTag, TagItem } from '../../../cpp/types/libkn/ffi_export';
import { TagError, ViewState } from '../../core/generated/SharedEnums';
import { AppContainer } from '../../core/state/AppContainer';
import { KeyboardPadding } from '../../ui/layout/KeyboardPadding';
import { NoteTagInputRow, NoteTagSelectionSection } from './components/NoteTagEditorSections';
import { NoteTagEditorViewModel } from './NoteTagEditorViewModel';

/** 编辑器独占单条笔记的会话，面板内容销毁时释放。 */
@ComponentV2
export struct NoteTagEditor {
  /** 本次会话的已保存笔记 ID。 */
  @Require @Once @Param noteId: string;
  /** 进程级应用依赖容器，默认提供游客容器。 */
  @Param container: AppContainer = AppContainer.guest();
  /** 写入期间由面板宿主拦截系统关闭请求。 */
  @Event onWritingChange: (writing: boolean) => void;
  /** 取消或保存成功时通知来源页收起面板。 */
  @Event onDismiss: () => void;
  private readonly model: NoteTagEditorViewModel = new NoteTagEditorViewModel(this.noteId, this.container);

  aboutToAppear(): void {
    this.model.startObserving();
  }

  aboutToDisappear(): void {
    this.model.close();
  }

  @Computed
  get writing(): boolean {
    return this.model.state.writing;
  }

  @Computed
  get saved(): boolean {
    return this.model.state.saved;
  }

  @Monitor('writing')
  private onWritingChanged(): void {
    this.onWritingChange(this.writing);
  }

  @Monitor('saved')
  private onSaved(): void {
    if (this.model.state.saved) {
      this.onDismiss();
    }
  }

  build() {
    KeyboardPadding() {
      NoteTagEditorContent({
        viewState: this.model.viewState,
        selected: this.model.selected,
        available: this.model.available,
        writing: this.writing,
        saved: this.saved,
        limit: this.model.state.tagLimit,
        tooMany: this.model.state.tooManyTags,
        error: this.model.error,
        onToggleTag: (id: string) => this.model.toggleTag(id),
        onAddNewTag: (name: string) => this.model.addNewTag(name),
        onRemoveNewTag: (name: string) => this.model.removeNewTag(name),
        onRetryRead: () => this.model.retryRead(),
        onSave: () => this.model.save(),
        onDismiss: this.onDismiss
      })
    }
  }
}

/** 单条笔记的标签面板，未点击添加的文本仅由输入行局部持有。 */
@ComponentV2
struct NoteTagEditorContent {
  @Param viewState: ViewState = ViewState.Loading;
  @Param selected: NoteTag[] = [];
  @Param available: TagItem[] = [];
  @Param writing: boolean = false;
  @Param saved: boolean = false;
  @Require @Param limit: number;
  @Param tooMany: boolean = false;
  @Param error: TagError | null = null;
  @Event onToggleTag: (id: string) => void;
  @Event onAddNewTag: (name: string) => boolean = () => false;
  @Event onRemoveNewTag: (name: string) => void;
  @Event onRetryRead: () => void;
  @Event onSave: () => void;
  @Event onDismiss: () => void;

  /** 写入期间及保存成功后的退场动画期间均锁定交互，避免按钮闪现或重复触发。 */
  @Computed
  get locked(): boolean {
    return this.writing || this.saved;
  }

  @Computed
  get canEdit(): boolean {
    return this.viewState === ViewState.Success && !this.locked && this.error !== TagError.MissingNote;
  }

  @Computed
  get canSave(): boolean {
    return this.canEdit && !this.tooMany;
  }

  @Computed
  get errorText(): string {
    switch (this.error) {
      case TagError.InvalidName:
        return '标签不能为空，也不能含空白、不可见字符或「#，。！？、,!?」';
      case TagError.NameConflict:
        return '已存在同名标签，请重新保存';
      case TagError.CountChanged:
        return '标签状态已变化，请重新保存';
      case TagError.MissingTag:
        return '部分标签已不存在，已自动移除';
      case TagError.MissingNote:
        return '该笔记已不存在';
      case TagError.WriteFailed:
        return '保存失败，请重试';
      default:
        return '';
    }
  }

  private clearFocus(): void {
    try {
      this.getUIContext().getFocusController().clearFocus();
    } catch {
      // 预览或测试环境中无 UIContext 时忽略焦点清理。
    }
  }

  @Builder
  header() {
    Stack() {
      Text('编辑标签')
        .fontSize(16)
        .fontWeight(FontWeight.Medium)
        .fontColor($r('app.color.ink'))
      Row() {
        Button('取消', { type: ButtonType.Normal })
          .height(44)
          .padding({ left: 12, right: 12 })
          .fontSize(15)
          .backgroundColor(Color.Transparent)
          .fontColor($r('app.color.muted'))
          .enabled(!this.locked)
          .onClick(() => {
            this.clearFocus();
            this.onDismiss();
          })
        Blank()
        if (this.locked) {
          Row() {
            LoadingProgress()
              .width(22)
              .height(22)
              .color($r('app.color.primary'))
              .accessibilityText('保存中')
          }
          .height(44)
          .padding({ left: 16, right: 16 })
          .alignItems(VerticalAlign.Center)
        } else {
          Button('保存', { type: ButtonType.Normal })
            .height(44)
            .padding({ left: 12, right: 12 })
            .fontSize(15)
            .fontWeight(FontWeight.Medium)
            .backgroundColor(Color.Transparent)
            .fontColor($r('app.color.link'))
            .enabled(this.canSave)
            .onClick(() => {
              this.clearFocus();
              this.onSave();
            })
        }
      }
      .width('100%')
      .alignItems(VerticalAlign.Center)
    }
    .width('100%')
    .padding({
      left: 4,
      right: 4,
      top: 8,
      bottom: 8
    })
  }

  build() {
    Column() {
      this.header()
      Divider()
        .strokeWidth(0.5)
        .color($r('app.color.divider'))
      Column({ space: 10 }) {
        NoteTagInputRow({
          canEdit: this.canEdit,
          onAddNewTag: this.onAddNewTag
        })
        if (this.viewState === ViewState.Success && this.error !== TagError.MissingNote) {
          Text('已选标签 ' + this.selected.length + '/' + this.limit + (this.tooMany ? '，请移除多余标签' : ''))
            .fontSize(13)
            .fontColor(this.tooMany ? $r('app.color.error') : $r('app.color.muted'))
        }
        if (this.errorText) {
          Text(this.errorText)
            .fontSize(13)
            .fontColor($r('app.color.error'))
        }
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
      .padding({
        left: 16,
        right: 16,
        top: 14,
        bottom: 10
      })
      Scroll() {
        NoteTagSelectionSection({
          viewState: this.viewState,
          selected: this.selected,
          available: this.available,
          canEdit: this.canEdit,
          missingNote: this.error === TagError.MissingNote,
          onToggleTag: this.onToggleTag,
          onRemoveNewTag: this.onRemoveNewTag,
          onRetryRead: this.onRetryRead
        })
          .padding({
            left: 16,
            right: 16,
            top: 2,
            bottom: 20
          })
      }
      .align(Alignment.Top)
      // 短内容按实际高度展示，标签过多时在最大高度内滚动，顶部标题与输入行保持固定。
      .constraintSize({ maxHeight: 480 })
      .flexShrink(1)
      .nestedScroll({
        scrollForward: NestedScrollMode.PARENT_FIRST,
        scrollBackward: NestedScrollMode.SELF_FIRST
      })
    }
    .width('100%')
    .backgroundColor($r('app.color.surface'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
  }
}

const previewAvailableTags: TagItem[] = [
  { id: '1', name: '灵感', count: 1 },
  { id: '2', name: '阅读', count: 2 },
  { id: '3', name: '咖啡', count: 4 }
];

@Preview({ title: '多选与新建 · 浅色', colorMode: 'light' })
@ComponentV2
struct EditorPreview {
  build() {
    NoteTagEditorContent({
      viewState: ViewState.Success,
      limit: 9,
      selected: [{ id: '1', name: '灵感' }, { id: null, name: '周末' }],
      available: previewAvailableTags
    })
  }
}

@Preview({ title: '选择超限 · 深色', colorMode: 'dark' })
@ComponentV2
struct OversizedEditorPreview {
  build() {
    NoteTagEditorContent({
      viewState: ViewState.Success,
      limit: 9,
      tooMany: true,
      selected: ['工作', '灵感', '阅读', '旅行', '摄影', '咖啡', '音乐', '日记', '运动', '周末']
        .map((name: string): NoteTag => ({ id: null, name })),
      available: previewAvailableTags
    })
  }
}

@Preview({ title: '非法名称错误 · 深色', colorMode: 'dark' })
@ComponentV2
struct InvalidNameEditorPreview {
  build() {
    NoteTagEditorContent({
      viewState: ViewState.Success,
      limit: 9,
      selected: [{ id: '1', name: '灵感' }],
      available: previewAvailableTags,
      error: TagError.InvalidName
    })
  }
}

@Preview({ title: '保存中 · 浅色', colorMode: 'light' })
@ComponentV2
struct WritingEditorPreview {
  build() {
    NoteTagEditorContent({
      viewState: ViewState.Success,
      limit: 9,
      writing: true,
      selected: [{ id: '1', name: '灵感' }, { id: null, name: '周末' }],
      available: previewAvailableTags
    })
  }
}

@Preview({ title: '加载中 · 浅色', colorMode: 'light' })
@ComponentV2
struct LoadingEditorPreview {
  build() {
    NoteTagEditorContent({
      viewState: ViewState.Loading,
      limit: 9
    })
  }
}

@Preview({ title: '读取失败 · 深色', colorMode: 'dark' })
@ComponentV2
struct FailedEditorPreview {
  build() {
    NoteTagEditorContent({
      viewState: ViewState.Failure,
      limit: 9
    })
  }
}

@Preview({ title: '笔记已不存在 · 浅色', colorMode: 'light' })
@ComponentV2
struct MissingNoteEditorPreview {
  build() {
    NoteTagEditorContent({
      viewState: ViewState.Success,
      limit: 9,
      error: TagError.MissingNote
    })
  }
}

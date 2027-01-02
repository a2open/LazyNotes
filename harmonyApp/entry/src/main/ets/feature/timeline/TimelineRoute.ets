import { AppContainer } from '../../core/state/AppContainer';
import { SelectedNoteResult } from '../search/SelectedNoteResult';
import { NoteTagEditor } from '../tags/NoteTagEditor';
import { TimeZoneObserver } from '../../core/time/TimeZoneObserver';
import { TimelineActions } from './TimelineActions';
import { TimelineScreen } from './TimelineScreen';
import { TimelineViewModel } from './TimelineViewModel';

/** 时间线留在导航栈中，返回时沿用同一份草稿、列表和滚动位置。 */
@ComponentV2
export struct TimelineRoute {
  /** 进程级应用依赖容器，默认提供游客容器。 */
  @Param container: AppContainer = AppContainer.guest();
  /** 打开当前空间的笔记搜索；传入标签 ID 时预选该标签，传 null 时不设筛选。 */
  @Event onOpenSearch: (id: string | null) => void;
  /** 顶栏与气泡头像共用的个人主页入口。 */
  @Event onOpenProfile: () => void;
  /** 页面独占时间线模型，显示和隐藏时复用同一会话。 */
  private readonly model: TimelineViewModel = new TimelineViewModel(this.container);
  /** 目标 ID 同时控制原生标签面板的显示。 */
  @Local private tagNoteId: string | null = null;
  /** 仅在请求关闭面板时读取，不参与页面渲染。 */
  private tagWriting: boolean = false;
  private readonly timeZoneObserver: TimeZoneObserver = new TimeZoneObserver();

  private openSearch(id: string | null): void {
    this.getUIContext().getFocusController().clearFocus();
    this.onOpenSearch(id);
  }

  /** 页面入口绑定 UI 事件，平台交互在调用业务方法前处理。 */
  private readonly actions: TimelineActions = {
    onOpenSearch: () => this.openSearch(null),
    onOpenTagSearch: (id: string) => this.openSearch(id),
    onOpenProfile: () => {
      // 跳转前清除输入焦点，避免返回时间线时键盘自动弹出。
      this.getUIContext().getFocusController().clearFocus();
      this.onOpenProfile();
    },
    onUpdateDraft: (text: string) => this.model.updateDraft(text),
    onSubmitNote: () => this.model.submitNote(),
    onRequestEdit: (id: string) => this.model.requestEdit(id),
    onEditTags: (id: string) => {
      this.getUIContext().getFocusController().clearFocus();
      // 上次保存可能先触发退场，新面板从未写入状态开始。
      this.tagWriting = false;
      this.tagNoteId = id;
    },
    onCancelEdit: () => this.model.cancelEdit(),
    onDeleteNote: (id: string) => this.model.deleteNote(id),
    onConfirmDiscardDraft: () => this.model.confirmDiscardDraft(),
    onDismissDiscardConfirmation: () => this.model.dismissDiscardConfirmation(),
    onRetryRead: () => this.model.retryRead(),
    onRetrySave: (id: string) => this.model.retrySave(id),
    onRetrySync: () => this.model.retrySync(),
    onAcknowledgeScroll: (id: string) => this.model.acknowledgeScroll(id)
  };

  private show(): void {
    this.model.refreshTime();
    this.model.startObserving();
    this.timeZoneObserver.start(() => this.model.refreshTime());
  }

  private hide(): void {
    this.timeZoneObserver.stop();
    this.model.stopObserving();
  }

  aboutToDisappear(): void {
    this.timeZoneObserver.stop();
    this.model.close();
  }

  @Builder
  private tagEditor() {
    // bindSheet 仅在有目标时创建内容，退场动画期间由编辑器保留初始 ID。
    NoteTagEditor({
      noteId: this.tagNoteId!,
      container: this.container,
      onWritingChange: (writing: boolean) => this.tagWriting = writing,
      onDismiss: () => this.tagNoteId = null
    })
  }

  build() {
    NavDestination() {
      TimelineScreen({
        title: this.model.identity?.timelineTitle ?? '懒人笔记',
        avatarPath: this.model.identity?.avatarPath ?? undefined,
        rows: this.model.rows,
        viewState: this.model.viewState,
        showReadErrorBanner: this.model.state.showReadErrorBanner,
        loading: this.model.state.loading,
        error: this.model.error,
        editingId: this.model.state.editingId,
        confirming: this.model.state.confirmation != null,
        scrollRequest: this.model.state.readyScrollRequest,
        highlightedId: this.model.state.highlightedId,
        draft: this.model.draft,
        canWrite: this.model.state.canWrite,
        writing: this.model.state.writing,
        actions: this.actions
      })
    }
    .hideTitleBar(true)
    .bindSheet(this.tagNoteId !== null, this.tagEditor, {
      height: SheetSize.FIT_CONTENT,
      dragBar: false,
      showClose: false,
      keyboardAvoidMode: SheetKeyboardAvoidMode.NONE,
      backgroundColor: $r('app.color.surface'),
      onWillDismiss: () => {
        if (!this.tagWriting) {
          this.tagNoteId = null;
        }
      }
    })
    .onResult((result: Object) => {
      if (result instanceof SelectedNoteResult) {
        this.model.locateNote(result.noteId);
      }
    })
    .onShown(() => this.show())
    .onHidden(() => this.hide())
  }
}

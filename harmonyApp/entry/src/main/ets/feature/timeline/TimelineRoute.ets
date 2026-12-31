import { TimeZoneObserver } from '../../core/time/TimeZoneObserver';
import { TimelineActions } from './TimelineActions';
import { TimelineScreen } from './TimelineScreen';
import { TimelineViewModel } from './TimelineViewModel';

/** 时间线留在导航栈中，返回时沿用同一份草稿、列表和滚动位置。 */
@ComponentV2
export struct TimelineRoute {
  /** 顶栏与气泡头像共用的个人主页入口。 */
  @Event onOpenProfile: () => void;
  /** 页面独占时间线模型，显示和隐藏时复用同一会话。 */
  private readonly model: TimelineViewModel = new TimelineViewModel();
  private readonly timeZoneObserver: TimeZoneObserver = new TimeZoneObserver();

  /** 页面入口绑定 UI 事件，平台交互在调用业务方法前处理。 */
  private readonly actions: TimelineActions = {
    onOpenProfile: () => {
      // 跳转前清除输入焦点，避免返回时间线时键盘自动弹出。
      this.getUIContext().getFocusController().clearFocus();
      this.onOpenProfile();
    },
    onUpdateDraft: (text: string) => this.model.updateDraft(text),
    onSubmitNote: () => this.model.submitNote(),
    onRequestEdit: (id: string) => this.model.requestEdit(id),
    onCancelEdit: () => this.model.cancelEdit(),
    onDeleteNote: (id: string) => this.model.deleteNote(id),
    onConfirmDiscardDraft: () => this.model.confirmDiscardDraft(),
    onDismissDiscardConfirmation: () => this.model.dismissDiscardConfirmation(),
    onRetryRead: () => this.model.retryRead(),
    onRetrySave: (id: string) => this.model.retrySave(id),
    onAcknowledgeScroll: (id: string) => this.model.acknowledgeScroll(id)
  };

  private show(): void {
    this.model.open(this.getUIContext().getHostContext()?.filesDir ?? '');
    this.timeZoneObserver.start(() => this.model.refreshTime());
  }

  private hide(): void {
    this.timeZoneObserver.stop();
    this.model.hide();
  }

  aboutToDisappear(): void {
    this.timeZoneObserver.stop();
    this.model.close();
  }

  build() {
    NavDestination() {
      TimelineScreen({
        rows: this.model.rows,
        viewState: this.model.viewState,
        showReadErrorBanner: this.model.state?.showReadErrorBanner ?? false,
        loading: this.model.state?.loading ?? true,
        error: this.model.error,
        editingId: this.model.state?.editingId ?? null,
        confirming: this.model.state?.confirmation != null,
        scroll: this.model.state?.readyScrollRequest?.id ?? null,
        draft: this.model.draft,
        canWrite: this.model.state?.canWrite ?? false,
        writing: this.model.state?.writing ?? false,
        actions: this.actions
      })
    }
    .hideTitleBar(true)
    .onShown(() => this.show())
    .onHidden(() => this.hide())
  }
}

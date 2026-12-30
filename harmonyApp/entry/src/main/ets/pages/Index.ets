import { KeyboardAvoidMode } from '@kit.ArkUI';
import kn from 'libkn.so';
import { TimeZoneObserver } from '../core/time/TimeZoneObserver';
import { TimelineActions } from '../feature/timeline/TimelineActions';
import { readTimelineError, readViewState } from '../feature/timeline/TimelineBridge';
import { TimelineScreen } from '../feature/timeline/TimelineScreen';
import { TimelineViewModel } from '../feature/timeline/TimelineViewModel';

@Entry
@ComponentV2
struct Index {
  /** 页面独占时间线模型，显示和隐藏时复用同一会话。 */
  private readonly model: TimelineViewModel = new TimelineViewModel(kn);
  private readonly timeZoneObserver: TimeZoneObserver = new TimeZoneObserver();

  /** 页面入口绑定 UI 事件，平台交互在调用业务方法前处理。 */
  private readonly actions: TimelineActions = {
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

  aboutToAppear(): void {
    // 键盘只压缩列表可用高度，避免整页上移遮住标题和短列表。
    this.getUIContext()
      .setKeyboardAvoidMode(KeyboardAvoidMode.RESIZE);
  }

  onPageShow(): void {
    this.model.open(
      this.getUIContext()
        .getHostContext()?.filesDir ?? '');
    this.timeZoneObserver.start(() => this.model.refreshTime());
  }

  onPageHide(): void {
    this.timeZoneObserver.stop();
    this.model.hide();
  }

  aboutToDisappear(): void {
    this.timeZoneObserver.stop();
    this.model.close();
  }

  build() {
    Column() {
      TimelineScreen({
        rows: this.model.rows,
        viewState: readViewState(this.model.state),
        showReadErrorBanner: this.model.state?.showReadErrorBanner ?? false,
        loading: this.model.state?.loading ?? true,
        error: readTimelineError(this.model.state),
        editingId: this.model.editingId,
        confirming: this.model.state?.confirmation != null,
        scroll: this.model.state?.readyScrollRequest?.id ?? null,
        draft: this.model.draft,
        canWrite: this.model.state?.canWrite ?? false,
        writing: this.model.state?.writing ?? false,
        actions: this.actions
      })
    }
  }
}

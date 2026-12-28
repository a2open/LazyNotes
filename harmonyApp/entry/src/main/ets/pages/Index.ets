import { KeyboardAvoidMode } from '@kit.ArkUI';
import kn from 'libkn.so';
import { TimeZoneObserver } from '../core/time/TimeZoneObserver';
import { TimelineActions } from '../feature/timeline/TimelineActions';
import { TimelineDraft } from '../feature/timeline/TimelineDraft';
import { TimelineScreen } from '../feature/timeline/TimelineScreen';
import { TimelineViewModel } from '../feature/timeline/TimelineViewModel';

@Entry
@Component
struct Index {
  /** 页面独占时间线模型，显示和隐藏时复用同一会话。 */
  @State private model: TimelineViewModel = new TimelineViewModel(kn, new TimelineDraft());
  private readonly timeZoneObserver: TimeZoneObserver = new TimeZoneObserver();

  private actions: TimelineActions = {
    onUpdateDraft: (text: string) => this.model.updateDraft(text),
    onSubmitNote: () => this.model.submitNote(),
    onRequestEdit: (id: string) => this.model.requestEdit(id),
    onCancelEdit: () => this.model.cancelEdit(),
    onDeleteNote: (id: string) => this.model.deleteNote(id),
    onConfirmDiscardDraft: () => this.model.confirmDiscardDraft(),
    onDismissDiscardConfirmation: () => this.model.dismissDiscardConfirmation(),
    onRetryRead: () => this.model.retryRead(),
    onRetrySave: (id: string) => this.model.retrySave(id),
    onAcknowledgeScroll: (id: string) => this.model.acknowledgeScroll(id),
    onAcknowledgeEditFocus: () => this.model.acknowledgeEditFocus()
  };

  aboutToAppear(): void {
    // 键盘只压缩列表可用高度，避免整页上移遮住标题和短列表。
    this.getUIContext().setKeyboardAvoidMode(KeyboardAvoidMode.RESIZE);
  }

  onPageShow(): void {
    this.model.open(this.getUIContext().getHostContext()?.filesDir ?? '');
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
        loading: this.model.state.loading,
        error: this.model.state.error,
        editingId: this.model.state.editingId,
        confirming: this.model.state.confirming,
        scroll: this.model.state.scroll,
        draft: this.model.draft,
        canWrite: this.model.state.canWrite,
        writing: this.model.state.writing,
        actions: this.actions
      })
    }
  }
}

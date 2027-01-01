import { parseTimelineError, parseViewState, type TimelineError, ViewState } from '../../core/generated/SharedEnums';
import kn from 'libkn.so';
import { TimelineDraft } from './TimelineDraft';
import type { FlowSubscription, NoteRow, ProfileIdentity, TimelineState, TimelineStore } from '../../../cpp/types/libkn/ffi_export';

/**
 * 首页时间线视图模型：管理原生 Store 与状态订阅，输入草稿仅驻留页面。
 * 页面隐藏时暂停状态订阅但保留 Store 与草稿，销毁时显式关闭 Store。
 */
@ObservedV2
export class TimelineViewModel {
  /** 直接发布共享层的不可变快照，首次回调前和关闭后为 null。 */
  @Trace state: TimelineState | null = null;
  /** 资料更新独立于列表和输入状态，跳过或清空昵称时使用共享层默认标题。 */
  @Trace identity: ProfileIdentity | null = null;
  /** 直接持有共享笔记行，由可见行组件读取展示字段。 */
  @Trace rows: NoteRow[] = [];
  /** 引用固定，正文、校验反馈和聚焦令牌由输入区独立观察。 */
  readonly draft: TimelineDraft = new TimelineDraft();
  private store?: TimelineStore;
  private subscription?: FlowSubscription;
  private identitySubscription?: FlowSubscription;

  /** 共享层首帧到达前显示加载状态。 */
  @Computed
  get viewState(): ViewState {
    return parseViewState(this.state?.viewState) ?? ViewState.Loading;
  }

  /** 首帧前和错误恢复后均不显示错误。 */
  @Computed
  get error(): TimelineError | null {
    return parseTimelineError(this.state?.error);
  }

  /** 首次显示创建 Store 并订阅，重新显示时复用 Store、刷新时间标签并恢复订阅。 */
  open(): void {
    if (this.subscription) {
      return;
    }
    if (!this.store) {
      // Store 在主线程同步载入或清空正文，页面隐藏期间也能收到异步写入的清空结果。
      this.store = kn.createTimelineStore((text: string): void => this.replaceDraft(text));
    } else {
      this.store.refreshTime();
    }
    this.identitySubscription = kn.observeTimelineIdentity(this.store, (identity: ProfileIdentity) => {
      this.identity = identity;
    });
    this.subscription = kn.observeTimeline(this.store,
      (next: TimelineState): void => this.applyState(next));
  }

  /** 页面隐藏时暂停状态订阅，保留 Store 和未提交的草稿。 */
  hide(): void {
    this.identitySubscription?.cancel();
    this.identitySubscription = undefined;
    this.subscription?.cancel();
    this.subscription = undefined;
  }

  /** 页面销毁时取消订阅并关闭 Store，可重复调用。 */
  close(): void {
    this.hide();
    this.store?.close();
    this.store = undefined;
    this.identity = null;
    this.state = null;
    this.rows = [];
  }

  /** 更新输入正文并按当前编辑模式重新计算校验反馈。 */
  updateDraft(text: string): void {
    this.draft.text = text;
    this.draft.feedback = kn.composerFeedback(text, this.state?.editingId != null);
  }

  /** 页面恢复或前台时区变化时刷新时间标签。 */
  refreshTime(): void {
    this.store?.refreshTime();
  }

  /** 提交当前草稿以新建笔记或保存编辑。 */
  submitNote(): void {
    this.store?.submit(this.draft.text);
  }

  /** 请求编辑目标笔记，由共享层决定是否需要确认放弃当前草稿。 */
  requestEdit(id: string): void {
    this.store?.requestEdit(id, this.draft.text.length > 0);
  }

  /** 放弃本次编辑并切回新建模式。 */
  cancelEdit(): void {
    this.store?.cancelEdit();
  }

  /** 删除指定笔记或移除未写入的失败项。 */
  deleteNote(id: string): void {
    this.store?.requestDelete(id);
  }

  /** 确认放弃草稿并回填目标笔记。 */
  confirmDiscardDraft(): void {
    this.store?.confirm();
  }

  /** 关闭确认框并保留草稿。 */
  dismissDiscardConfirmation(): void {
    this.store?.dismiss();
  }

  /** 按 ID 重试本地写入，不覆盖当前草稿。 */
  retrySave(id: string): void {
    this.store?.retrySave(id);
  }

  /** 云端同步失败时唤醒笔记与标签重传，页面关闭后忽略迟到点击。 */
  retrySync(): void {
    if (this.store) {
      kn.requestNoteSync();
    }
  }

  /** 读取失败后重新订阅时间线。 */
  retryRead(): void {
    this.store?.retryRead();
  }

  /** 返回结果可先于页面恢复到达，隐藏期间仍由原会话保留定位请求。 */
  locateNote(id: string): void {
    this.store?.locateNote(id);
  }

  /** 列表完成定位后消费对应滚动请求。 */
  acknowledgeScroll(id: string): void {
    this.store?.acknowledgeScroll(id);
  }

  private replaceDraft(text: string): void {
    this.updateDraft(text);
    // 重选同一笔记时 editingId 不变，只要前台订阅期间回填了非空白编辑正文就递增聚焦令牌。
    if (this.subscription && text.trim()
      .length > 0) {
      this.draft.focusToken += 1;
    }
  }

  private applyState(next: TimelineState): void {
    const previous = this.state;
    const editing = next.editingId !== null;
    // 在 Kotlin 侧判断行引用，页面字段变化时沿用原数组。
    if (!previous || !next.sharesRowsWith(previous)) {
      this.rows = next.rows;
    }
    this.state = next;
    // 编辑模式切换时，同一段含 # 的文本校验规则会变化。
    if (editing !== (previous !== null && previous.editingId !== null)) {
      this.draft.feedback = kn.composerFeedback(this.draft.text, editing);
    }
  }
}

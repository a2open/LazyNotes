import { readInputFeedback, readTimelineRows, readTimelineState } from './TimelineBridge';
import type { FlowSubscription, TimelineStore, TimelineBridge, TimelineState } from './TimelineBridge';
import { TimelineDraft } from './TimelineDraft';
import { INITIAL_TIMELINE_STATE } from './TimelineModels';
import type { NoteRow, TimelineUiState } from './TimelineModels';

/**
 * 首页时间线视图模型：管理原生 Store 与状态订阅，输入草稿仅驻留页面。
 * 页面隐藏时暂停状态订阅但保留 Store 与草稿，销毁时显式关闭 Store。
 */
@ObservedV2
export class TimelineViewModel {
  /** 页面字段整体替换，变更时通知订阅页面状态的组件。 */
  @Trace state: TimelineUiState = INITIAL_TIMELINE_STATE;
  /** 复用最近一次转换的列表数组，随状态快照更新。 */
  @Trace rows: NoteRow[] = [];
  /** 引用固定，正文和校验反馈由输入区独立观察。 */
  readonly draft: TimelineDraft;
  private readonly bridge: TimelineBridge;
  private readonly onRequestInputFocus?: () => void;
  private store?: TimelineStore;
  private subscription?: FlowSubscription;
  private lastSnapshot?: TimelineState;

  constructor(
    bridge: TimelineBridge,
    draft: TimelineDraft = new TimelineDraft(),
    onRequestInputFocus?: () => void
  ) {
    this.bridge = bridge;
    this.draft = draft;
    this.onRequestInputFocus = onRequestInputFocus;
  }

  /** 首次显示创建 Store 并订阅，重新显示时复用 Store、刷新时间标签并恢复订阅。 */
  open(dir: string): void {
    if (this.subscription) {
      return;
    }
    if (!this.store) {
      // Store 在主线程同步载入或清空正文，页面隐藏期间也能收到异步写入的清空结果。
      this.store = this.bridge.createTimelineStore(dir, (text: string): void => this.replaceDraft(text));
    } else {
      this.store.refreshTime();
    }
    this.subscription = this.bridge.observeTimeline(this.store,
      (next: TimelineState): void => this.applyState(next));
  }

  /** 页面隐藏时暂停状态订阅，保留 Store 和未提交的草稿。 */
  hide(): void {
    this.subscription?.cancel();
    this.subscription = undefined;
  }

  /** 页面销毁时取消订阅并关闭 Store，可重复调用。 */
  close(): void {
    this.hide();
    this.store?.close();
    this.store = undefined;
    this.lastSnapshot = undefined;
  }

  /** 更新输入正文并按当前编辑模式重新计算校验反馈。 */
  updateDraft(text: string): void {
    this.draft.text = text;
    this.draft.feedback = readInputFeedback(this.bridge, text, this.state.editingId !== '');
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

  /** 读取失败后重新订阅时间线。 */
  retryRead(): void {
    this.store?.retryRead();
  }

  /** 列表完成定位后消费对应滚动请求。 */
  acknowledgeScroll(id: string): void {
    this.store?.acknowledgeScroll(id);
  }

  private replaceDraft(text: string): void {
    this.draft.text = text;
    this.draft.feedback = readInputFeedback(this.bridge, text, this.state.editingId !== '');
    // 重选同一笔记时 editingId 不变，只要前台订阅期间回填了非空白编辑正文就再次触发聚焦事件。
    if (this.subscription && text.trim().length > 0) {
      this.onRequestInputFocus?.();
    }
  }

  private applyState(next: TimelineState): void {
    const nextState = readTimelineState(next, this.state);
    const nextRows = readTimelineRows(next, this.lastSnapshot);
    const editingChanged = (nextState.editingId !== '') !== (this.state.editingId !== '');
    this.lastSnapshot = next;
    if (nextRows !== undefined) {
      this.rows = nextRows;
    }
    if (nextState !== this.state) {
      this.state = nextState;
    }
    // 编辑模式切换时，同一段含 # 的文本校验规则会变化，需按新模式同步刷新反馈。
    if (editingChanged) {
      this.draft.feedback = readInputFeedback(this.bridge, this.draft.text, nextState.editingId !== '');
    }
  }
}

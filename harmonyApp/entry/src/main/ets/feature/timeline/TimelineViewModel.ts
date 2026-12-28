import { readInputFeedback, readTimelineRows, readTimelineState } from './TimelineBridge';
import type { FlowSubscription, OhosTimelineSession, TimelineBridge, TimelineState } from './TimelineBridge';
import { INITIAL_TIMELINE_STATE } from './TimelineModels';
import type { NoteRow, TimelineInput, TimelineUiState } from './TimelineModels';

/**
 * 首页时间线视图模型：管理原生会话与状态订阅，输入草稿仅驻留页面。
 * 页面隐藏时暂停状态订阅但保留会话与草稿，销毁时显式关闭会话。
 */
export class TimelineViewModel {
  /** 页面字段整体替换，ArkUI 只需观察模型的第一层。 */
  state: TimelineUiState = INITIAL_TIMELINE_STATE;
  /** 复用最近一次转换的列表数组，随状态快照更新。 */
  rows: NoteRow[] = [];
  /** 引用固定，正文、校验反馈与编辑聚焦请求由输入区独立观察。 */
  readonly draft: TimelineInput;
  private readonly bridge: TimelineBridge;
  private session?: OhosTimelineSession;
  private subscription?: FlowSubscription;
  private lastSnapshot?: TimelineState;

  constructor(bridge: TimelineBridge, draft: TimelineInput) {
    this.bridge = bridge;
    this.draft = draft;
  }

  /** 首次显示创建会话并订阅，重新显示时复用会话、刷新时间标签并恢复订阅。 */
  open(dir: string): void {
    if (this.subscription) {
      return;
    }
    if (!this.session) {
      // Store 在主线程同步载入或清空正文，页面隐藏期间也能收到异步写入的清空结果。
      this.session = new this.bridge.OhosTimelineSession(dir, {
        onReplaceDraft: (text: string): void => this.replaceDraft(text)
      });
    } else {
      this.session.refreshTime();
    }
    this.subscription = this.session.observe({
      onStateChanged: (next: TimelineState): void => this.applyState(next)
    });
  }

  /** 页面隐藏时暂停状态订阅，保留会话和未提交的草稿。 */
  hide(): void {
    this.subscription?.cancel();
    this.subscription = undefined;
  }

  /** 页面销毁时取消订阅并关闭会话，可重复调用。 */
  close(): void {
    this.hide();
    this.session?.close();
    this.session = undefined;
    this.lastSnapshot = undefined;
  }

  /** 更新输入正文并按当前编辑模式重新计算校验反馈。 */
  updateDraft(text: string): void {
    this.draft.text = text;
    this.draft.feedback = readInputFeedback(this.bridge, text, this.state.editingId !== '');
  }

  /** 视图消费编辑回填聚焦请求后回执清除标记。 */
  acknowledgeEditFocus(): void {
    this.draft.editFocusRequested = false;
  }

  /** 页面恢复或前台时区变化时刷新时间标签。 */
  refreshTime(): void {
    this.session?.refreshTime();
  }

  /** 提交当前草稿以新建笔记或保存编辑。 */
  submitNote(): void {
    this.session?.submit(this.draft.text);
  }

  /** 请求编辑目标笔记，由共享层决定是否需要确认放弃当前草稿。 */
  requestEdit(id: string): void {
    this.session?.requestEdit(id, this.draft.text.length > 0);
  }

  /** 放弃本次编辑并切回新建模式。 */
  cancelEdit(): void {
    this.session?.cancelEdit();
  }

  /** 删除指定笔记或移除未写入的失败项。 */
  deleteNote(id: string): void {
    this.session?.requestDelete(id);
  }

  /** 确认放弃草稿并回填目标笔记。 */
  confirmDiscardDraft(): void {
    this.session?.confirm();
  }

  /** 关闭确认框并保留草稿。 */
  dismissDiscardConfirmation(): void {
    this.session?.dismiss();
  }

  /** 按 ID 重试本地写入，不覆盖当前草稿。 */
  retrySave(id: string): void {
    this.session?.retrySave(id);
  }

  /** 读取失败后重新订阅时间线。 */
  retryRead(): void {
    this.session?.retryRead();
  }

  /** 列表完成定位后消费对应滚动请求。 */
  acknowledgeScroll(id: string): void {
    this.session?.acknowledgeScroll(id);
  }

  private replaceDraft(text: string): void {
    this.draft.text = text;
    this.draft.feedback = readInputFeedback(this.bridge, text, this.state.editingId !== '');
    this.draft.editFocusRequested = text.trim().length > 0;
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

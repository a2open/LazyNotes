import type {
  FlowSubscription,
  NoteRow as SharedNoteRow,
  NoteTag,
  TimelineStore,
  createTimelineStore,
  observeTimeline,
  composerFeedback,
  TimelineState
} from 'libkn.so';
import { EMPTY_FEEDBACK } from './TimelineModels';
import type { ComposerFeedback, NoteRow, TimelineUiState } from './TimelineModels';

export type { FlowSubscription, TimelineStore, TimelineState };

/** 直接复用 AKInterop 生成的Store 工厂、订阅函数和无状态校验函数，测试可注入替身。 */
export interface TimelineBridge {
  readonly createTimelineStore: typeof createTimelineStore;
  readonly observeTimeline: typeof observeTimeline;
  readonly composerFeedback: typeof composerFeedback;
}

/** 先在 Kotlin 侧比较列表引用。返回 undefined 时页面复用原数组，避免重复读取原生行。 */
export function readTimelineRows(state: TimelineState, previous?: TimelineState): NoteRow[] | undefined {
  if (previous && state.sharesRowsWith(previous)) {
    return undefined;
  }
  return state.rows.map((row: SharedNoteRow): NoteRow => ({
    id: row.id,
    body: row.body,
    time: row.timeLabel ?? '',
    status: row.saveStatus.name,
    tags: row.tags.map((tag: NoteTag): string => tag.name)
  }));
}

/** 原生属性每次访问都要跨语言。每项只读一次，仅行或草稿变化时复用原页面对象。 */
export function readTimelineState(state: TimelineState, current: TimelineUiState): TimelineUiState {
  const error = state.error;
  const scroll = state.readyScrollRequest;
  const next: TimelineUiState = {
    loading: state.loading,
    canWrite: state.canWrite,
    writing: state.writing,
    editingId: state.editingId ?? '',
    confirming: state.confirmation !== null,
    error: error ? error.name : '',
    scroll: scroll ? scroll.id : ''
  };
  if (next.loading === current.loading && next.canWrite === current.canWrite && next.writing === current.writing &&
    next.editingId === current.editingId && next.confirming === current.confirming &&
    next.error === current.error && next.scroll === current.scroll) {
    return current;
  }
  return next;
}

/** 输入栏只持有本地值，首次渲染和清空新建草稿时跳过原生校验。 */
export function readInputFeedback(bridge: TimelineBridge, text: string, editing: boolean): ComposerFeedback {
  if (!text && !editing) {
    return EMPTY_FEEDBACK;
  }
  const result = bridge.composerFeedback(text, editing);
  return {
    canSubmit: result.canSubmit,
    showSubmit: result.showSubmit,
    counter: result.counter ?? '',
    warning: result.warning,
    tagsOnly: result.tagsOnly
  };
}

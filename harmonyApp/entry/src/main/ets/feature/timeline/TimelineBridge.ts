import type {
  FlowSubscription,
  TimelineStore,
  createTimelineStore,
  observeTimeline,
  composerFeedback,
  TimelineState
} from '../../../cpp/types/libkn/ffi_export';
import { SaveStatus, TimelineError, ViewState } from './TimelineModels';

export type { FlowSubscription, TimelineStore, TimelineState };

/** 直接复用 AKInterop 生成的 Store 工厂、订阅函数和无状态校验函数，测试可注入替身。 */
export interface TimelineBridge {
  readonly createTimelineStore: typeof createTimelineStore;
  readonly observeTimeline: typeof observeTimeline;
  readonly composerFeedback: typeof composerFeedback;
}

// 原生枚举的 name 只声明为 string，仅接受共享声明中存在的成员。
function readEnumName<T extends string>(members: { readonly [K in T]: K }, name: string, label: string): T {
  if (!Object.prototype.hasOwnProperty.call(members, name)) {
    throw new Error(`未知的${label}：${name}`);
  }
  return name as T;
}

/** 仅在渲染笔记行时校验原生枚举名。 */
export function readSaveStatus(name: string): SaveStatus {
  return readEnumName(SaveStatus, name, '笔记保存状态');
}

/** 首帧到达前显示加载状态。 */
export function readViewState(state: TimelineState | null): ViewState {
  return state === null ? ViewState.Loading : readEnumName(ViewState, state.viewState.name, '页面状态');
}

/** 仅转换原生错误枚举，保留无错误时的空值。 */
export function readTimelineError(state: TimelineState | null): TimelineError | null {
  const error = state?.error;
  return error ? readEnumName(TimelineError, error.name, '时间线错误') : null;
}

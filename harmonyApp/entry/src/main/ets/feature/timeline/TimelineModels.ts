import type {
  ComposerFeedback,
  SaveStatus as SharedSaveStatus,
  TimelineError as SharedTimelineError,
  ViewState as SharedViewState
} from '../../../cpp/types/libkn/ffi_export';

export type { ComposerFeedback, NoteRow, NoteTag } from '../../../cpp/types/libkn/ffi_export';

/** 从 AKInterop 的静态属性推导枚举名，预览和测试无需加载原生库。 */
export type SaveStatus = Exclude<keyof typeof SharedSaveStatus, 'prototype'>;

/** 键和值都必须与共享枚举名一致，避免比较原生包装对象的引用。 */
export const SaveStatus: { readonly [K in SaveStatus]: K } = {
  Pending: 'Pending',
  Saving: 'Saving',
  Saved: 'Saved',
  Failed: 'Failed'
};

/** 页面错误沿用共享枚举名称，未发生错误时使用 null。 */
export type TimelineError = Exclude<keyof typeof SharedTimelineError, 'prototype'>;

/** 编译时检查所有共享错误都有对应的本地常量。 */
export const TimelineError: { readonly [K in TimelineError]: K } = {
  ReadFailed: 'ReadFailed',
  WriteFailed: 'WriteFailed',
  MissingNote: 'MissingNote'
};

/** 共享层决定列表、加载、空态和失败页的展示优先级。 */
export type ViewState = Exclude<keyof typeof SharedViewState, 'prototype'>;

/** 本地常量与共享展示状态一一对应，预览无需加载原生库。 */
export const ViewState: { readonly [K in ViewState]: K } = {
  Loading: 'Loading',
  Failure: 'Failure',
  Empty: 'Empty',
  Success: 'Success'
};

/** 草稿初始化时的默认反馈，供首次渲染和预览使用。 */
export const EMPTY_FEEDBACK: ComposerFeedback = {
  canSubmit: false,
  showSubmit: false,
  counter: null,
  warning: false,
  tagsOnly: false
};

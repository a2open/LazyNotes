/** 列表和草稿独立更新，页面其余字段以不可变对象一起发布。 */
export interface TimelineUiState {
  readonly loading: boolean;
  readonly canWrite: boolean;
  readonly writing: boolean;
  /** 空串表示新建，非空时由同一个 ID 驱动高亮和输入校验。 */
  readonly editingId: string;
  readonly confirming: boolean;
  readonly error: string;
  readonly scroll: string;
}

/** 首次收到共享状态前禁止写入。 */
export const INITIAL_TIMELINE_STATE: TimelineUiState = {
  loading: true, canWrite: false, writing: false, editingId: '', confirming: false, error: '', scroll: ''
};

/** 时间线只投影游客页面需要的字段。 */
export interface NoteRow {
  id: string;
  body: string;
  time: string;
  tags: string[];
  status: string;
}

/** 提交资格和可见提示互相独立，标签达到上限时显示计数。 */
export interface ComposerFeedback {
  canSubmit: boolean;
  showSubmit: boolean;
  counter: string;
  warning: boolean;
  tagsOnly: boolean;
}

/** 首次渲染和清空新建草稿时无需调用原生校验。 */
export const EMPTY_FEEDBACK: ComposerFeedback = {
  canSubmit: false, showSubmit: false, counter: '', warning: false, tagsOnly: false
};

/** 草稿由页面模型更新，输入栏单独观察正文、校验结果与编辑聚焦请求。 */
export interface TimelineInput {
  text: string;
  feedback: ComposerFeedback;
  /** 仅由共享层回填非空白编辑正文触发，输入栏聚焦后通过回调清除。 */
  editFocusRequested: boolean;
}

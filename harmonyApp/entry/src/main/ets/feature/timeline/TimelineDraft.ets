import type { ComposerFeedback } from '../../../cpp/types/libkn/ffi_export';

/** 草稿初始化时的默认反馈，供首次渲染和预览使用。 */
export const EMPTY_FEEDBACK: ComposerFeedback = {
  canSubmit: false,
  showSubmit: false,
  counter: null,
  warning: false,
  tagsOnly: false
};

/** 页面内共享同一份草稿。逐字输入只更新输入栏，避免重新向列表传递全部笔记。 */
@ObservedV2
export class TimelineDraft {
  /** 用户原始输入或共享层回填的编辑正文。 */
  @Trace text: string;
  /** 与当前正文和编辑模式相符的提交资格与提示。 */
  @Trace feedback: ComposerFeedback;
  /** 前台回填非空白编辑正文时递增，驱动输入栏一次性聚焦并将光标移至文末。 */
  @Trace focusToken: number = 0;

  constructor(text: string = '', feedback: ComposerFeedback = EMPTY_FEEDBACK) {
    this.text = text;
    this.feedback = feedback;
  }
}

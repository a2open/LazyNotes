import { ComposerFeedback, EMPTY_FEEDBACK, TimelineInput } from './TimelineModels';

/** 页面内共享同一份草稿。逐字输入只更新输入栏，避免重新向列表传递全部笔记。 */
@Observed
export class TimelineDraft implements TimelineInput {
  /** 用户原始输入或共享层回填的编辑正文。 */
  text: string;
  /** 与当前正文和编辑模式相符的提交资格与提示。 */
  feedback: ComposerFeedback;
  /** 仅由共享层回填非空白编辑正文触发，普通输入不会重新唤起键盘。 */
  editFocusRequested: boolean = false;

  constructor(text: string = '', feedback: ComposerFeedback = EMPTY_FEEDBACK) {
    this.text = text;
    this.feedback = feedback;
  }
}

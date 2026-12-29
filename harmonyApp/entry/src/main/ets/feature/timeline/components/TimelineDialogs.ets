import { UIContext } from '@kit.ArkUI';

/** 使用原生确认框，点取消、点遮罩和系统返回都保留原草稿。 */
export function showTimelineConfirmationDialog(
  context: UIContext,
  onConfirmDiscardDraft: () => void,
  onDismissDiscardConfirmation: () => void
): void {
  context.showAlertDialog({
    title: '提示',
    message: '当前输入的内容将丢失，是否继续编辑？',
    alignment: DialogAlignment.Center,
    primaryButton: {
      value: '取消', fontColor: $r('app.color.muted'), action: onDismissDiscardConfirmation
    },
    secondaryButton: {
      value: '继续编辑', fontColor: $r('app.color.primary'), action: onConfirmDiscardDraft
    },
    cancel: onDismissDiscardConfirmation
  });
}

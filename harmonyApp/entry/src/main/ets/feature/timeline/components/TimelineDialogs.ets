import { UIContext } from '@kit.ArkUI';

/**
 * 弹出放弃草稿的原生确认框；点击取消、遮罩或系统返回均保留原草稿。
 *
 * @param onConfirmDiscardDraft 点击「继续编辑」确认放弃当前草稿时触发。
 * @param onDismissDiscardConfirmation 点击「取消」、遮罩或系统返回保留草稿时触发。
 */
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

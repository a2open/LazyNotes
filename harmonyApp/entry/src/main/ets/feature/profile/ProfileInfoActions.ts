/** 个人信息页面事件，预览默认不访问相册或账号。 */
export class ProfileInfoActions {
  onBack: () => void = () => {};
  onPickAvatar: () => void = () => {};
  onOpenNicknameEditor: () => void = () => {};
  onUpdateNicknameDraft: (input: string) => void = () => {};
  onDismissNicknameEditor: () => void = () => {};
  /** 保存空白昵称时恢复默认标题和称呼。 */
  onSaveNickname: () => void = () => {};
}

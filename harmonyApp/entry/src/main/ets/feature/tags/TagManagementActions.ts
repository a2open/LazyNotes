/** 页面入口绑定标签管理事件，预览使用无副作用的默认操作。 */
export class TagManagementActions {
  /** 按稳定标签 ID 打开检索。 */
  onSelectTag: (id: string) => void = () => {};
  /** 返回个人主页。 */
  onBack: () => void = () => {};
  /** 重新订阅标签列表，保留已打开弹窗中的输入草稿。 */
  onRetryRead: () => void = () => {};
  /** 按稳定的标签 ID 请求打开重命名弹窗。 */
  onRequestRename: (id: string) => void = () => {};
  /** 原样同步重命名草稿，提交时由共享层统一校验。 */
  onUpdateRenameInput: (name: string) => void = () => {};
  /** 请求确认移除指定标签的全部笔记关联。 */
  onRequestDelete: (id: string) => void = () => {};
  /** 取消按钮、遮罩和系统返回共用，写入期间由共享层拒绝关闭。 */
  onDismissDialog: () => void = () => {};
  /** 提交当前重命名草稿。 */
  onConfirmRename: () => void = () => {};
  /** 按弹窗展示的关联数量确认删除。 */
  onConfirmDelete: () => void = () => {};
}

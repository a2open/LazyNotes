/** 标签管理事件，选择、重命名和删除均按标签 ID 指定目标。 */
export class TagManagementActions {
  /** 打开预选该标签的检索页。 */
  onSelectTag: (id: string) => void = () => {};
  onBack: () => void = () => {};
  /** 重新订阅标签列表，保留已打开弹窗中的输入草稿。 */
  onRetryRead: () => void = () => {};
  /** 请求打开重命名弹窗。 */
  onRequestRename: (id: string) => void = () => {};
  /** 原样同步重命名草稿，提交时由共享层统一校验。 */
  onUpdateRenameInput: (name: string) => void = () => {};
  /** 请求确认移除指定标签的全部笔记关联。 */
  onRequestDelete: (id: string) => void = () => {};
  /** 取消按钮、遮罩和系统返回共用，写入期间由共享层拒绝关闭。 */
  onDismissDialog: () => void = () => {};
  onConfirmRename: () => void = () => {};
  /** 按弹窗展示的关联数量确认删除。 */
  onConfirmDelete: () => void = () => {};
}

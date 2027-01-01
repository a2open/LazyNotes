/** 页面入口绑定时间线事件，预览使用无副作用的默认操作。 */
export class TimelineActions {
  onOpenSearch: () => void = () => {};
  /** 按已保存的标签 ID 进入检索。 */
  onOpenTagSearch: (id: string) => void = () => {};
  /** 从顶栏更多或气泡头像打开个人主页。 */
  onOpenProfile: () => void = () => {};
  /** 原样上报输入，保留空白和换行。 */
  onUpdateDraft: (text: string) => void = () => {};
  /** 发送或保存当前草稿。 */
  onSubmitNote: () => void = () => {};
  /** 按笔记 ID 切换编辑目标。重选当前笔记会直接回填原文。 */
  onRequestEdit: (id: string) => void = () => {};
  /** 打开已保存笔记的标签面板。 */
  onEditTags: (id: string) => void = () => {};
  /** 退出编辑并清空输入框。 */
  onCancelEdit: () => void = () => {};
  onDeleteNote: (id: string) => void = () => {};
  /** 确认用目标笔记替换草稿。 */
  onConfirmDiscardDraft: () => void = () => {};
  /** 关闭确认框并保留草稿。 */
  onDismissDiscardConfirmation: () => void = () => {};
  /** 首屏或保留列表时重新读取。 */
  onRetryRead: () => void = () => {};
  /** 按笔记 ID 重试本地新建，不改动当前草稿。 */
  onRetrySave: (id: string) => void = () => {};
  /** 重试当前账号的云端同步，不重复新增笔记。 */
  onRetrySync: () => void = () => {};
  /** 列表发起定位后回传目标笔记 ID，搜索定位由此触发高亮。 */
  onAcknowledgeScroll: (id: string) => void = () => {};
}

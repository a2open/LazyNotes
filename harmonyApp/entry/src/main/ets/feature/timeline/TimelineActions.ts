/** 页面入口绑定时间线事件，预览使用无副作用的默认操作。 */
export class TimelineActions {
  /** 从顶栏进入搜索。 */
  onOpenSearch: () => void = () => {};
  /** 按已保存的标签 ID 进入检索。 */
  onOpenTagSearch: (id: string) => void = () => {};
  /** 从顶栏更多或气泡头像打开个人主页。 */
  onOpenProfile: () => void = () => {};
  /** 原样上报输入框文本。 */
  onUpdateDraft: (text: string) => void = () => {};
  /** 发送或保存当前草稿。 */
  onSubmitNote: () => void = () => {};
  /** 请求编辑指定笔记，是否需要确认由共享层决定。 */
  onRequestEdit: (id: string) => void = () => {};
  /** 打开已保存笔记的标签面板。 */
  onEditTags: (id: string) => void = () => {};
  /** 退出当前编辑。 */
  onCancelEdit: () => void = () => {};
  /** 删除指定笔记。 */
  onDeleteNote: (id: string) => void = () => {};
  /** 确认用目标笔记替换草稿。 */
  onConfirmDiscardDraft: () => void = () => {};
  /** 关闭确认框并保留草稿。 */
  onDismissDiscardConfirmation: () => void = () => {};
  /** 首屏或保留列表时重新读取。 */
  onRetryRead: () => void = () => {};
  /** 只重试指定失败项。 */
  onRetrySave: (id: string) => void = () => {};
  /** 云端同步失败时唤醒笔记与标签推拉重试。 */
  onRetrySync: () => void = () => {};
  /** 列表完成定位后消费滚动请求。 */
  onAcknowledgeScroll: (id: string) => void = () => {};
}

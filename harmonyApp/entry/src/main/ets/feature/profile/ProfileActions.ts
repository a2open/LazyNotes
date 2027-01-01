/** 由页面入口提供可用的操作，未接入的功能不展示对应行。 */
export interface ProfileActions {
  /** 返回时间线。 */
  onBack: () => void;
  /** 仅已登录账号可以从身份行进入个人信息。 */
  onOpenProfileInfo?: () => void;
  /** 打开统一的登录与注册入口。 */
  onOpenAuth?: () => void;
  /** 仅在原会话已失效时提供。 */
  onReauthenticate?: () => void;
  /** 仅已登录账号手动触发同步或失败重试。 */
  onRequestManualSync?: () => void;
  /** 已确认注销后继续未完成的清理。 */
  onRequestDeleteAccount?: () => void;
  /** 查看聊天记录。 */
  onOpenSearch?: () => void;
  /** 管理标签。 */
  onOpenTagManagement?: () => void;
  /** 打开设置。 */
  onOpenSettings?: () => void;
}

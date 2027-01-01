/** 由页面入口提供可用的操作，未接入的功能不展示对应行。 */
export interface ProfileActions {
  onBack: () => void;
  /** 仅已登录账号可以从身份行进入个人信息。 */
  onOpenProfileInfo?: () => void;
  /** 游客登录和注册共用此入口。 */
  onOpenAuth?: () => void;
  /** 仅在原会话已失效时提供。 */
  onReauthenticate?: () => void;
  /** 仅已登录账号手动触发同步或失败重试。 */
  onRequestManualSync?: () => void;
  /** 从主页继续未完成的注销清理。 */
  onRequestDeleteAccount?: () => void;
  onOpenSearch?: () => void;
  onOpenTagManagement?: () => void;
  onOpenSettings?: () => void;
}

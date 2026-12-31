/** 由页面入口提供可用的操作，未接入的功能不展示对应行。 */
export interface ProfileActions {
  /** 返回时间线。 */
  onBack: () => void;
  /** 打开统一的登录与注册入口。 */
  onOpenAuth?: () => void;
  /** 查看聊天记录。 */
  onOpenSearch?: () => void;
  /** 管理标签。 */
  onOpenTagManagement?: () => void;
  /** 打开设置。 */
  onOpenSettings?: () => void;
}

/** 游客主页当前可见的入口及内容分组。 */
export interface ProfileMenu extends ProfileActions {
  /** 搜索或标签管理至少有一项可用时显示分组。 */
  showContentEntries: boolean;
  /** 两行都可用时才在中间画分隔线。 */
  showContentDivider: boolean;
}

/** 按当前回调决定入口显隐。复用行的 @Event 保留首次绑定的函数，点击时再读取最新回调。 */
export function resolveProfileMenu(getActions: () => ProfileActions): ProfileMenu {
  const actions = getActions();
  const hasSearch = actions.onOpenSearch !== undefined;
  const hasTags = actions.onOpenTagManagement !== undefined;
  return {
    onBack: () => getActions().onBack(),
    onOpenAuth: actions.onOpenAuth ? () => getActions().onOpenAuth?.() : undefined,
    onOpenSearch: hasSearch ? () => getActions().onOpenSearch?.() : undefined,
    onOpenTagManagement: hasTags ? () => getActions().onOpenTagManagement?.() : undefined,
    onOpenSettings: actions.onOpenSettings ? () => getActions().onOpenSettings?.() : undefined,
    showContentEntries: hasSearch || hasTags,
    showContentDivider: hasSearch && hasTags
  };
}

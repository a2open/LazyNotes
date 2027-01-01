import { ProfileScreen } from './ProfileScreen';
import type { ProfileActions } from './ProfileActions';
import { ProfileViewModel } from './ProfileViewModel';

/** 个人主页的身份和统计订阅跟随目的页可见性。 */
@ComponentV2
export struct ProfileRoute {
  /** 游客没有个人信息入口。 */
  @Param onOpenProfileInfo: (() => void) | undefined = undefined;
  /** 未配置环境或已登录时不提供入口。 */
  @Param onOpenAuth: (() => void) | undefined = undefined;
  /** 打开当前空间的笔记搜索。 */
  @Event onOpenSearch: () => void;
  /** 和系统返回共用导航栈。 */
  @Event onBack: () => void;
  /** 从主页进入标签管理列表。 */
  @Event onOpenTagManagement: () => void;

  private readonly model: ProfileViewModel = new ProfileViewModel();
  @Computed
  get actions(): ProfileActions {
    return {
      onOpenProfileInfo: this.onOpenProfileInfo,
      onOpenAuth: this.onOpenAuth,
      onOpenSearch: () => this.onOpenSearch(),
      onBack: () => this.onBack(),
      onOpenTagManagement: () => this.onOpenTagManagement()
    };
  }

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    NavDestination() {
      ProfileScreen({
        identity: this.model.state?.identity ?? null,
        stats: this.model.state?.stats ?? null,
        actions: this.actions,
        onRetryStats: () => this.model.retryStats()
      })
    }
    .hideTitleBar(true)
    .onShown(() => this.model.open())
    .onHidden(() => this.model.hide())
  }
}

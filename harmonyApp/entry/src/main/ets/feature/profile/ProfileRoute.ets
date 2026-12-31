import { ProfileScreen } from './ProfileScreen';
import type { ProfileActions } from './ProfileActions';
import { ProfileViewModel } from './ProfileViewModel';

/** 游客个人主页的统计订阅跟随目的页可见性。 */
@ComponentV2
export struct ProfileRoute {
  /** 打开游客笔记搜索。 */
  @Event onOpenSearch: () => void;
  /** 和系统返回共用导航栈。 */
  @Event onBack: () => void;
  /** 从主页进入标签管理列表。 */
  @Event onOpenTagManagement: () => void;

  private readonly model: ProfileViewModel = new ProfileViewModel();
  private readonly actions: ProfileActions = {
    onOpenSearch: () => this.onOpenSearch(),
    onBack: () => this.onBack(),
    onOpenTagManagement: () => this.onOpenTagManagement()
  };

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    NavDestination() {
      ProfileScreen({
        stats: this.model.stats,
        actions: this.actions,
        onRetryStats: () => this.model.retryStats()
      })
    }
    .hideTitleBar(true)
    .onShown(() => this.model.open())
    .onHidden(() => this.model.hide())
  }
}

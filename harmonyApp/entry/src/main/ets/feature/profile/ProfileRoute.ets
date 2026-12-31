import { ProfileScreen } from './ProfileScreen';
import type { ProfileActions } from './ProfileActions';
import { ProfileViewModel } from './ProfileViewModel';

/** 游客个人主页只开放返回入口，统计订阅跟随目的页可见性。 */
@ComponentV2
export struct ProfileRoute {
  /** 和系统返回共用导航栈。 */
  @Event onBack: () => void;

  private readonly model: ProfileViewModel = new ProfileViewModel();
  private readonly actions: ProfileActions = { onBack: () => this.onBack() };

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
    .onShown(() => this.model.open(this.getUIContext().getHostContext()?.filesDir ?? ''))
    .onHidden(() => this.model.hide())
  }
}

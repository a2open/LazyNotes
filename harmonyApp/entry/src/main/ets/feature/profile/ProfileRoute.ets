import { AppContainer } from '../../core/state/AppContainer';
import { parseProfileError, parseProfileSyncStatus, ProfileSyncStatus } from '../../core/generated/SharedEnums';
import { ProfileScreen } from './ProfileScreen';
import type { ProfileActions } from './ProfileActions';
import { ProfileViewModel } from './ProfileViewModel';

/** 个人主页的身份、同步状态和统计订阅跟随目的页可见性。 */
@ComponentV2
export struct ProfileRoute {
  @Param container: AppContainer = AppContainer.guest();
  @Event onOpenProfileInfo: () => void;
  /** 游客登录注册和失效账号重新登录共用认证页。 */
  @Event onOpenAuth: () => void;
  @Event onOpenSettings: () => void;
  @Event onOpenSearch: () => void;
  /** 和系统返回共用导航栈。 */
  @Event onBack: () => void;
  @Event onOpenTagManagement: () => void;

  private readonly model: ProfileViewModel = new ProfileViewModel(this.container);
  @Computed
  get actions(): ProfileActions {
    const state = this.model.state;
    // 重新打开清理弹窗后 postponed 会复位，冻结中的账号仍不能重新登录或同步。
    const cleanupPending = state.deletionPostponed || state.deleteAccountDialog?.cleanupStarted === true;
    const canAuthenticate = this.model.isAuthConfigured && !cleanupPending;
    const signedIn = state.identity.signedIn;
    return {
      onOpenProfileInfo: signedIn ? this.onOpenProfileInfo : undefined,
      onOpenAuth: canAuthenticate && !signedIn ? this.onOpenAuth : undefined,
      onReauthenticate: canAuthenticate && parseProfileSyncStatus(state.syncStatus) ===
        ProfileSyncStatus.ReauthenticationRequired ? this.onOpenAuth : undefined,
      onRequestManualSync: signedIn && !cleanupPending ? () => this.model.requestManualSync() : undefined,
      onRequestDeleteAccount: cleanupPending ? () => this.model.requestDeleteAccount() : undefined,
      onOpenSettings: () => this.onOpenSettings(),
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
        identity: this.model.state.identity,
        stats: this.model.state.stats,
        syncStatus: parseProfileSyncStatus(this.model.state.syncStatus),
        error: parseProfileError(this.model.state.error),
        actions: this.actions,
        onRetryStats: () => this.model.retryStats()
      })
    }
    .hideTitleBar(true)
    .onShown(() => this.model.startObserving())
    .onHidden(() => this.model.stopObserving())
  }
}

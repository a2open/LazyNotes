import { bundleManager } from '@kit.AbilityKit';
import { AppContainer } from '../../core/state/AppContainer';
import { ProfileViewModel } from '../profile/ProfileViewModel';
import { SettingsScreen } from './SettingsScreen';

/** 从当前身份读取账号入口，版本取自已安装应用。 */
@ComponentV2
export struct SettingsRoute {
  @Param container: AppContainer = AppContainer.guest();
  @Event onBack: () => void;
  @Event onOpenAccountSecurity: () => void;
  private readonly model: ProfileViewModel = new ProfileViewModel(this.container, false);
  @Local private versionName: string = '';

  aboutToAppear(): void {
    try {
      this.versionName = bundleManager.getBundleInfoForSelfSync(
        bundleManager.BundleFlag.GET_BUNDLE_INFO_DEFAULT
      )
        .versionName;
    } catch {
      // 无法读取包信息时仍提供应用说明。
      this.versionName = '';
    }
  }

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    NavDestination() {
      SettingsScreen({
        signedIn: this.model.state.identity.signedIn,
        deletionPostponed: this.model.state.deletionPostponed,
        versionName: this.versionName,
        onBack: this.onBack,
        onOpenAccountSecurity: this.onOpenAccountSecurity,
        onRequestSignOut: () => this.model.requestSignOut()
      })
    }
    .hideTitleBar(true)
    .onShown(() => this.model.startObserving())
    .onHidden(() => this.model.stopObserving())
  }
}

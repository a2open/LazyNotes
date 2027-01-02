import { AppContainer } from '../../core/state/AppContainer';
import { ProfileViewModel } from '../profile/ProfileViewModel';
import { AccountSecurityScreen } from './AccountSecurityScreen';
import { ChangePasswordViewModel } from './ChangePasswordViewModel';

/** 只从个人资料订阅当前邮箱和操作权限，改密会话按需创建。 */
@ComponentV2
export struct AccountSecurityRoute {
  @Param container: AppContainer = AppContainer.guest();
  @Event onBack: () => void;
  private readonly profile: ProfileViewModel = new ProfileViewModel(this.container, false);
  private readonly password: ChangePasswordViewModel = new ChangePasswordViewModel(this.container);

  aboutToDisappear(): void {
    this.password.close();
    this.profile.close();
  }

  build() {
    NavDestination() {
      AccountSecurityScreen({
        email: this.profile.state.identity.email ?? '',
        active: this.profile.state.canEditProfile,
        deletionVisible: !!this.profile.state.deleteAccountDialog,
        deletionPostponed: this.profile.state.deletionPostponed,
        passwordState: this.password.state,
        onBack: this.onBack,
        onOpenChangePassword: () => this.password.open(),
        onDismissChangePassword: () => this.password.close(),
        onSendCode: () => this.password.sendCode(),
        onSubmit: (old: string, password: string, confirmation: string, code: string) => {
          this.password.submit(old, password, confirmation, code);
        },
        onRequestDeleteAccount: () => this.profile.requestDeleteAccount()
      })
    }
    .hideTitleBar(true)
    .onShown(() => {
      this.profile.startObserving();
      this.password.resume();
    })
    .onHidden(() => {
      this.password.hide();
      this.profile.stopObserving();
    })
  }
}

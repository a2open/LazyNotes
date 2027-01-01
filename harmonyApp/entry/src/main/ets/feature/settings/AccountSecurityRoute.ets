import { ProfileViewModel } from '../profile/ProfileViewModel';
import { AccountSecurityScreen } from './AccountSecurityScreen';
import { ChangePasswordViewModel } from './ChangePasswordViewModel';

/** 只从个人资料订阅当前邮箱和操作权限，改密会话按需创建。 */
@ComponentV2
export struct AccountSecurityRoute {
  @Event onBack: () => void;
  private readonly profile: ProfileViewModel = new ProfileViewModel(false);
  private readonly password: ChangePasswordViewModel = new ChangePasswordViewModel();

  aboutToDisappear(): void {
    this.password.close();
    this.profile.close();
  }

  build() {
    NavDestination() {
      AccountSecurityScreen({
        email: this.profile.state?.identity.email ?? '',
        active: this.profile.state?.canEditProfile ?? false,
        deletionVisible: !!this.profile.state?.deleteAccountDialog,
        deletionPostponed: this.profile.state?.deletionPostponed ?? false,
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
      this.profile.open();
      this.password.resume();
    })
    .onHidden(() => {
      this.password.hide();
      this.profile.hide();
    })
  }
}

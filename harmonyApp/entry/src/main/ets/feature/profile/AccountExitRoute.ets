import { AccountExitDialogs } from './components/AccountExitDialogs';
import { ProfileViewModel } from './ProfileViewModel';

/** 退出和注销共用一个窗口。页面只负责发起操作，窗口持续观察共享层的清理结果。 */
@ComponentV2
export struct AccountExitRoute {
  private readonly model: ProfileViewModel = new ProfileViewModel(false);

  aboutToAppear(): void {
    this.model.open();
  }

  aboutToDisappear(): void {
    this.model.close();
  }

  build() {
    AccountExitDialogs({
      signOut: this.model.state?.signOutDialog ?? null,
      deletion: this.model.state?.deleteAccountDialog ?? null,
      onDismiss: () => this.model.dismissExitDialog(),
      onConfirmSignOut: () => this.model.confirmSignOut(),
      onSendDeleteCode: () => this.model.sendDeleteCode(),
      onUpdateDeleteCode: (input: string) => this.model.updateDeleteCode(input),
      onConfirmDeleteAccount: () => this.model.confirmDeleteAccount()
    })
  }
}

import { type AppRootSession, getAppRootSession } from '../core/state/AppContainer';
import { GuestMergeDialog } from '../feature/auth/components/GuestMergeDialog';
import { AccountExitDialogs } from '../feature/profile/components/AccountExitDialogs';
import { ProfileViewModel } from '../feature/profile/ProfileViewModel';
import { AppNavigation } from '../navigation/AppNavigation';
import { IndexViewModel } from './IndexViewModel';

@Entry
@ComponentV2
struct Index {
  private readonly rootSession: AppRootSession = getAppRootSession();
  private readonly model: IndexViewModel = new IndexViewModel(this.rootSession.accountStore);
  private readonly exitModel: ProfileViewModel = new ProfileViewModel(this.rootSession.container, false);

  aboutToAppear(): void {
    this.model.startObserving();
    this.exitModel.startObserving();
  }

  aboutToDisappear(): void {
    this.model.close();
    this.exitModel.close();
  }

  build() {
    Stack() {
      if (this.model.session) {
        AppNavigation({
          sessionKey: this.model.session.sessionKey,
          container: this.rootSession.container,
          canOpenAuth: () => this.model.canOpenAuth()
        })
      }
      // 切回游客会清空导航栈，清理失败时仍需保留退出与注销弹窗以支持重试。
      AccountExitDialogs({
        signOut: this.exitModel.state.signOutDialog,
        deletion: this.exitModel.state.deleteAccountDialog,
        onDismiss: () => this.exitModel.dismissExitDialog(),
        onConfirmSignOut: () => this.exitModel.confirmSignOut(),
        onSendDeleteCode: () => this.exitModel.sendDeleteCode(),
        onUpdateDeleteCode: (input: string) => this.exitModel.updateDeleteCode(input),
        onConfirmDeleteAccount: () => this.exitModel.confirmDeleteAccount()
      })
      GuestMergeDialog({
        dialog: this.model.guestMergeDialog,
        onDismiss: () => this.model.dismissGuestMerge(),
        onConfirm: () => this.model.confirmGuestMerge()
      })
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
  }
}

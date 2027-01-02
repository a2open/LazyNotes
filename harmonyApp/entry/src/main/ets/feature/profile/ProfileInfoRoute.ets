import type { ProfileIdentity } from '../../../cpp/types/libkn/ffi_export';
import { AppContainer } from '../../core/state/AppContainer';
import { parseProfileError, parseProfileSyncStatus, ProfileSyncStatus } from '../../core/generated/SharedEnums';
import { AvatarPicker } from '../../ui/image/AvatarCache';
import { ProfileInfoActions } from './ProfileInfoActions';
import { ProfileInfoScreen } from './ProfileInfoScreen';
import { ProfileViewModel } from './ProfileViewModel';

/** 仅订阅账号和编辑状态，返回后由个人主页恢复自己的统计和身份订阅。 */
@ComponentV2
export struct ProfileInfoRoute {
  @Param container: AppContainer = AppContainer.guest();
  @Event onBack: () => void;
  private readonly model: ProfileViewModel = new ProfileViewModel(this.container, false, false);
  private readonly picker: AvatarPicker = new AvatarPicker();
  private readonly actions: ProfileInfoActions = {
    onBack: () => this.onBack(),
    onPickAvatar: () => {
      if (this.model.state.canEditProfile) {
        this.picker.pick(this.getUIContext(), (path: string) => this.model.replaceAvatar(path));
      }
    },
    onOpenNicknameEditor: () => this.model.openNicknameEditor(),
    onUpdateNicknameDraft: (input: string) => this.model.updateNicknameDraft(input),
    onDismissNicknameEditor: () => this.model.dismissNicknameEditor(),
    onSaveNickname: () => this.model.saveNickname()
  };

  @Computed
  get identity(): ProfileIdentity {
    return this.model.state.identity;
  }

  aboutToDisappear(): void {
    this.picker.cancel();
    this.model.close();
  }

  build() {
    NavDestination() {
      if (this.identity.signedIn) {
        ProfileInfoScreen({
          email: this.identity.email ?? '',
          avatarPath: this.identity.avatarPath ?? undefined,
          nicknameSummary: this.identity.nicknameSummary,
          canEditProfile: this.model.state.canEditProfile,
          reauthenticationRequired:
          parseProfileSyncStatus(this.model.state.syncStatus) === ProfileSyncStatus.ReauthenticationRequired,
          uploadingAvatar: this.model.state.uploadingAvatar || this.picker.picking,
          avatarPickFailed: this.picker.failed,
          nicknameDraft: this.model.state.nicknameDraft,
          savingNickname: this.model.state.savingNickname,
          canSaveNickname: this.model.state.canSaveNickname,
          error: parseProfileError(this.model.state.error),
          actions: this.actions
        })
      }
    }
    .hideTitleBar(true)
    .onShown(() => this.model.startObserving())
    .onHidden(() => this.model.stopObserving())
  }
}

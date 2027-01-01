import { ProfileError } from '../../core/generated/SharedEnums';
import { ActionRow } from '../../ui/component/ActionRow';
import { AppDialogHost } from '../../ui/component/AppDialogs';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { UserAvatar } from '../../ui/component/UserAvatar';
import { NicknameEditorDialogCard } from './components/ProfileDialogs';
import { ProfileInfoActions } from './ProfileInfoActions';

/** 展示只读登录邮箱及已保存的资料，草稿只在昵称弹窗中显示。 */
@ComponentV2
export struct ProfileInfoScreen {
  @Require @Param email: string;
  /** 无头像或加载失败时使用内置人像。 */
  @Param avatarPath: string | undefined = undefined;
  /** 未保存自定义昵称时显示「未设置」。 */
  @Require @Param nicknameSummary: string;
  @Param canEditProfile: boolean = false;
  @Param reauthenticationRequired: boolean = false;
  /** 从开始选图到上传结束，锁定两行编辑入口。 */
  @Param uploadingAvatar: boolean = false;
  @Param avatarPickFailed: boolean = false;
  /** 空串允许保存，null 表示关闭弹窗。 */
  @Param nicknameDraft: string | null = null;
  @Param savingNickname: boolean = false;
  @Param canSaveNickname: boolean = false;
  /** 头像错误显示在页内，昵称错误只在弹窗显示。 */
  @Param error: ProfileError | null = null;
  @Param actions: ProfileInfoActions = new ProfileInfoActions();
  private readonly dialogHost: AppDialogHost = new AppDialogHost();

  @Monitor('nicknameDraft')
  syncDialog(): void {
    if (this.nicknameDraft === null) {
      this.dialogHost.close();
      return;
    }
    this.dialogHost.open(
      this.getUIContext(),
      () => {
        this.nicknameEditor();
      },
      this.actions.onDismissNicknameEditor,
      () => !this.savingNickname
    );
  }

  aboutToDisappear(): void {
    this.dialogHost.close();
  }

  @Builder
  private nicknameEditor() {
    NicknameEditorDialogCard({
      draft: this.nicknameDraft ?? '',
      saving: this.savingNickname,
      canSave: this.canSaveNickname,
      error: this.error,
      onUpdateDraft: this.actions.onUpdateNicknameDraft,
      onDismiss: this.actions.onDismissNicknameEditor,
      onSave: this.actions.onSaveNickname
    })
  }

  @Builder
  private avatarRow() {
    Button({ type: ButtonType.Normal }) {
      Row({ space: 8 }) {
        Text('头像')
          .fontSize(16)
          .fontColor($r('app.color.ink'))
          .layoutWeight(1)
        if (this.uploadingAvatar) {
          Text('更新中…')
            .fontSize(14)
            .fontColor($r('app.color.muted'))
        }
        UserAvatar({ avatarPath: this.avatarPath, avatarSize: 44 })
        SymbolGlyph($r('sys.symbol.chevron_right'))
          .fontSize(16)
          .fontColor([$r('app.color.muted')])
      }
      .width('100%')
      .padding(
        {
          left: 17,
          right: 17,
          top: 12,
          bottom: 12
        })
    }
    .id('profileAvatar')
    .width('100%')
    .backgroundColor($r('app.color.field'))
    .accessibilityText(this.uploadingAvatar ? '头像更新中' : '更换头像')
    .enabled(this.canEditProfile && !this.uploadingAvatar)
    .onClick(this.actions.onPickAvatar)
  }

  @Builder
  private sectionDivider() {
    Divider()
      .strokeWidth(0.5)
      .color($r('app.color.divider'))
      .margin({ left: 17 })
  }

  @Builder
  private profileRows() {
    Column() {
      this.avatarRow()
      this.sectionDivider()
      ActionRow({
        title: '昵称',
        trailingText: this.nicknameSummary,
        actionEnabled: this.canEditProfile && !this.uploadingAvatar,
        onAction: this.actions.onOpenNicknameEditor
      })
      this.sectionDivider()
      Row({ space: 16 }) {
        Text('邮箱')
          .fontSize(16)
          .fontColor($r('app.color.ink'))
        Text(this.email)
          .layoutWeight(1)
          .textAlign(TextAlign.End)
          .fontSize(14)
          .fontColor($r('app.color.muted'))
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
      }
      .width('100%')
      .padding(
        {
          left: 17,
          right: 17,
          top: 15,
          bottom: 15
        })
    }
    .backgroundColor($r('app.color.field'))
  }

  @Builder
  private feedback() {
    if (this.avatarPickFailed || this.error === ProfileError.AvatarUploadFailed) {
      Text(this.avatarPickFailed ? '无法读取图片，请重新选择' : '头像更新失败，已保留原头像')
        .fontSize(13)
        .fontColor($r('app.color.error'))
        .margin({ left: 17 })
    } else if (!this.canEditProfile && !this.uploadingAvatar && !this.savingNickname) {
      Text(this.reauthenticationRequired ? '会话已失效，请重新登录后修改资料' : '当前离线，恢复网络后可修改资料')
        .fontSize(13)
        .fontColor($r('app.color.muted'))
        .margin({ left: 17 })
    }
  }

  build() {
    Column() {
      PageTopBar({ title: '个人信息', onBack: this.actions.onBack })
      Scroll() {
        Column({ space: 10 }) {
          this.profileRows()
          this.feedback()
        }
        .alignItems(HorizontalAlign.Start)
        .width('100%')
        .padding({ top: 12, bottom: 24 })
      }
      .align(Alignment.Top)
      .layoutWeight(1)
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
    .onAppear(() => this.syncDialog())
  }
}

@Preview({ title: '个人信息 · 浅色', colorMode: 'light' })
@ComponentV2
struct ProfileInfoLightPreview {
  build() {
    ProfileInfoScreen({ email: 'xiaoman@example.com', nicknameSummary: '小满', canEditProfile: true })
  }
}

@Preview({ title: '个人信息 · 深色只读', colorMode: 'dark' })
@ComponentV2
struct ProfileInfoDarkPreview {
  build() {
    ProfileInfoScreen({ email: 'xiaoman@example.com', nicknameSummary: '小满' })
  }
}

@Preview({ title: '头像更新失败', colorMode: 'light' })
@ComponentV2
struct ProfileInfoAvatarFailedPreview {
  build() {
    ProfileInfoScreen({
      email: 'xiaoman@example.com',
      nicknameSummary: '小满',
      canEditProfile: true,
      error: ProfileError.AvatarUploadFailed
    })
  }
}

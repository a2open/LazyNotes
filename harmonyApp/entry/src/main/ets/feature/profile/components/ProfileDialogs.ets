import { ProfileError } from '../../../core/generated/SharedEnums';
import { AppDialogCard } from '../../../ui/component/AppDialogs';

/** 修改昵称的纯展示卡片，超长和保存失败时都保留用户输入。 */
@ComponentV2
export struct NicknameEditorDialogCard {
  /** 仅编辑草稿，空串表示可保存为默认称呼。 */
  @Require @Param draft: string;
  /** 保存期间同时锁定输入和取消。 */
  @Param saving: boolean = false;
  @Param canSave: boolean = false;
  /** 只展示与昵称相关的错误。 */
  @Param error: ProfileError | null = null;
  @Event onUpdateDraft: (input: string) => void;
  @Event onDismiss: () => void;
  @Event onSave: () => void;

  build() {
    AppDialogCard({
      title: '修改昵称',
      confirmText: this.saving ? '保存中…' : '保存',
      confirmColor: $r('app.color.link'),
      canDismiss: !this.saving,
      canConfirm: this.canSave,
      onDismiss: this.onDismiss,
      onConfirm: this.onSave
    }) {
      Column({ space: 8 }) {
        TextInput({ text: this.draft, placeholder: '留空恢复默认标题' })
          .id('nicknameDraft')
          .height(46)
          .fontSize(16)
          .fontColor($r('app.color.ink'))
          .placeholderColor($r('app.color.muted'))
          .backgroundColor($r('app.color.field'))
          .borderRadius(8)
          .defaultFocus(true)
          .enabled(!this.saving)
          .onChange(this.onUpdateDraft)
          .enterKeyType(EnterKeyType.Done)
          .onSubmit(() => {
            if (this.canSave) {
              this.onSave();
            }
          })
        if (this.error === ProfileError.NicknameTooLong || this.error === ProfileError.NicknameSaveFailed) {
          Text(this.error === ProfileError.NicknameTooLong ? '昵称最多 24 字' : '昵称保存失败，请重试')
            .fontSize(13)
            .fontColor($r('app.color.error'))
        }
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
    }
  }
}

@Preview({ title: '修改昵称 · 浅色', colorMode: 'light' })
@ComponentV2
struct NicknameEditorLightPreview {
  build() {
    NicknameEditorDialogCard({ draft: '小满', canSave: true })
  }
}

@Preview({ title: '保存失败 · 深色', colorMode: 'dark' })
@ComponentV2
struct NicknameEditorFailedPreview {
  build() {
    NicknameEditorDialogCard({ draft: '小满', canSave: true, error: ProfileError.NicknameSaveFailed })
  }
}

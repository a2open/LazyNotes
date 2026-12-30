import { pasteboard } from '@kit.BasicServicesKit';
import { SaveStatus } from '../../../core/generated/SharedEnums';
import { NoteBubbleMenu } from './NoteBubbleMenu';

/** 仅包裹气泡内容，时间、头像和独立重试按钮不响应长按。 */
@ComponentV2
export struct NoteRowInteraction {
  @Require @Param body: string;
  @Require @Param status: SaveStatus;
  @Require @Param canShowMenu: boolean;
  @Param editing: boolean = false;
  @Param canWrite: boolean = false;
  @Event onRequestEdit: () => void;
  @Event onDeleteNote: () => void;
  @Event onRetrySave: () => void;
  @Require @BuilderParam content: () => void;
  @Local private menuVisible: boolean = false;
  /** 本轮菜单选中的回调，只在浮层关闭后消费一次。 */
  private pendingAction?: () => void;

  private async copyBody(): Promise<void> {
    let message = '已复制';
    try {
      await pasteboard.getSystemPasteboard()
        .setData(pasteboard.createData(pasteboard.MIMETYPE_TEXT_PLAIN, this.body));
    } catch {
      message = '复制失败';
    }
    try {
      this.getUIContext()
        .getPromptAction()
        .showToast({ message: message });
    } catch {
      // 页面可能已随异步复制完成而退出。
      return;
    }
  }

  private closeWith(action: () => void): void {
    this.pendingAction = action;
    this.menuVisible = false;
  }

  private dismissMenu(): void {
    // 浮层退场后再交给确认框或输入法，点空白关闭时没有待执行动作。
    this.menuVisible = false;
    const action = this.pendingAction;
    this.pendingAction = undefined;
    action?.();
  }

  @Builder
  menu() {
    NoteBubbleMenu({
      failed: this.status === SaveStatus.Failed,
      canWrite: this.canWrite,
      onCopy: () => this.closeWith(() => this.copyBody()),
      onEditOrRetry: () => this.closeWith(() => {
        if (!this.canWrite) {
          return;
        }
        if (this.status === SaveStatus.Failed) {
          this.onRetrySave();
        } else {
          this.onRequestEdit();
        }
      }),
      onDelete: () => this.closeWith(() => {
        if (this.canWrite) {
          this.onDeleteNote();
        }
      })
    })
  }

  build() {
    Stack({ alignContent: Alignment.TopEnd }) {
      this.content()
    }
    // 给描边留出一圈底色，深色气泡也能辨认编辑状态。内外间距相抵，切换时不改变换行。
    .padding(1)
    .margin(-1)
    .outline({ width: this.editing ? 2.5 : 0, color: $r('app.color.highlight'), radius: 9 })
    .constraintSize({
      maxWidth: this.status === SaveStatus.Saving || this.status === SaveStatus.Failed ? 'calc(100% - 48vp)' : '100%'
    })
    .gesture(
      LongPressGesture()
        .onAction(() => {
          if (this.canShowMenu) {
            this.menuVisible = true;
          }
        }))
    .bindPopup(this.menuVisible, {
      builder: this.menu,
      placement: Placement.Top,
      targetSpace: 8,
      enableArrow: false,
      popupColor: $r('app.color.menu'),
      backgroundBlurStyle: BlurStyle.NONE,
      radius: 8,
      autoCancel: true,
      focusable: true,
      onStateChange: (event) => {
        if (!event.isVisible) {
          this.dismissMenu();
        }
      }
    })
  }
}

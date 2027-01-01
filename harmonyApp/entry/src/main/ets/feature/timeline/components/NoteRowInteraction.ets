import { BusinessError, pasteboard } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { SaveStatus } from '../../../core/generated/SharedEnums';
import { NoteBubbleMenu } from './NoteBubbleMenu';

/** 仅包裹气泡内容，时间、头像和独立重试按钮不响应长按。 */
@ComponentV2
export struct NoteRowInteraction {
  /** 笔记正文，供长按菜单「复制」写入系统剪贴板。 */
  @Require @Param body: string;
  /** 保存状态，决定是否预留左侧状态图标宽度及菜单展示「编辑」或「重试」。 */
  @Require @Param status: SaveStatus;
  /** 是否存在云端同步失败标记；为 true 时左侧需预留感叹号按钮宽度，菜单保持已保存项操作。 */
  @Param syncFailed: boolean = false;
  /** 控制长按气泡是否弹出操作菜单。 */
  @Require @Param canShowMenu: boolean;
  /** 控制长按菜单是否显示「标签」入口。 */
  @Require @Param canEditTags: boolean;
  /** 编辑和检索定位共用描边，默认不显示。 */
  @Param showHighlight: boolean = false;
  /** 是否允许写入类菜单操作；默认 false 时菜单仅保留「复制」。 */
  @Param canWrite: boolean = false;
  @Event onRequestEdit: () => void;
  /** 打开已保存笔记的标签面板。 */
  @Event onEditTags: () => void;
  @Event onDeleteNote: () => void;
  @Event onRetrySave: () => void;
  /** 气泡主体内容插槽，长按交互与高亮描边仅作用于该区域。 */
  @Require @BuilderParam content: () => void;
  @Local private menuVisible: boolean = false;

  private async copyBody(): Promise<void> {
    let message = '已复制';
    try {
      await pasteboard.getSystemPasteboard()
        .setData(pasteboard.createData(pasteboard.MIMETYPE_TEXT_PLAIN, this.body));
    } catch (error) {
      message = '复制失败';
      hilog.warn(0, 'LazyNotes', '剪贴板写入失败，错误码 %{public}d', (error as BusinessError).code);
    }
    try {
      this.getUIContext()
        .getPromptAction()
        .showToast({ message });
    } catch (error) {
      hilog.warn(0, 'LazyNotes', '复制结果提示失败，错误码 %{public}d', (error as BusinessError).code);
    }
  }

  @Builder
  menu() {
    NoteBubbleMenu({
      failed: this.status === SaveStatus.Failed,
      canWrite: this.canWrite,
      canEditTags: this.canEditTags,
      onEditTags: () => {
        this.menuVisible = false;
        this.onEditTags();
      },
      onCopy: () => {
        this.menuVisible = false;
        this.copyBody();
      },
      onEditOrRetry: () => {
        this.menuVisible = false;
        if (this.status === SaveStatus.Failed) {
          this.onRetrySave();
        } else {
          this.onRequestEdit();
        }
      },
      onDelete: () => {
        this.menuVisible = false;
        this.onDeleteNote();
      }
    })
  }

  build() {
    Stack({ alignContent: Alignment.TopEnd }) {
      this.content()
    }
    // 外层圆角跟随气泡的 6 vp 圆角和 1 vp 留白，避免直角边界裁掉描边内侧。
    .padding(1)
    .margin(-1)
    .borderRadius(7)
    .outline({ width: this.showHighlight ? 2.5 : 0, color: $r('app.color.highlight'), radius: 9 })
    .constraintSize({
      maxWidth: this.syncFailed || this.status === SaveStatus.Saving || this.status === SaveStatus.Failed
        ? 'calc(100% - 48vp)'
        : '100%'
    })
    .gesture(
      LongPressGesture()
        .onAction(() => {
          if (this.canShowMenu) {
            this.menuVisible = true;
          }
        })
    )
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
        this.menuVisible = event.isVisible;
      }
    })
  }
}

import { promptAction, type UIContext } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';

/**
 * 管理单个原生弹窗，处理遮罩点击和系统返回。
 * 通过页面的 V2 `@Builder` 原位刷新内容，保留输入焦点。
 */
export class AppDialogHost {
  private controller?: promptAction.DialogController;

  /**
   * 窗口已打开时复用现有弹窗。
   *
   * @param builder 系统背板透明，圆角背景由 {@link AppDialogCard} 提供。
   * @param onDismiss 允许关闭时响应遮罩或返回键。打开失败时也会调用。
   * @param canDismiss 每次关闭请求时重新判断，默认允许遮罩和返回键关闭。
   */
  open(
    context: UIContext,
    builder: CustomBuilder,
    onDismiss: () => void,
    canDismiss: () => boolean = () => true
  ): void {
    if (this.controller) {
      return;
    }
    const controller = new promptAction.DialogController();
    this.controller = controller;
    // 异步打开可能晚于 close 或下一次 open 返回，仅清理当前仍生效的控制器。
    const onOpenFailed = (): void => {
      if (this.controller !== controller) {
        return;
      }
      this.controller = undefined;
      onDismiss();
      hilog.error(0, 'LazyNotes', '无法打开弹窗');
    };
    try {
      context.getPromptAction()
        .presentCustomDialog(builder, controller, {
          alignment: DialogAlignment.Center,
          backgroundColor: Color.Transparent,
          backgroundBlurStyle: BlurStyle.NONE,
          shadow: { radius: 0, color: Color.Transparent },
          onWillDismiss: () => {
            if (this.controller === controller && canDismiss()) {
              onDismiss();
            }
          }
        })
        .catch(onOpenFailed);
    } catch {
      onOpenFailed();
    }
  }

  /** 关闭当前已打开的原生弹窗；未打开时无副作用。 */
  close(): void {
    this.controller?.close();
    this.controller = undefined;
  }
}

/** 通用弹窗卡片，可脱离窗口宿主独立预览。 */
@ComponentV2
export struct AppDialogCard {
  /** 读屏按原文朗读标题。 */
  @Require @Param title: string;
  /** 同时作为确认按钮的无障碍名称。 */
  @Require @Param confirmText: string;
  /** 传 null 时隐藏取消按钮。 */
  @Param dismissText: string | null = '取消';
  /** 主确认按钮可用态文本颜色，默认使用主题主色。 */
  @Param confirmColor: ResourceColor = $r('app.color.primary');
  @Param canDismiss: boolean = true;
  @Param canConfirm: boolean = false;
  @Event onDismiss: () => void;
  @Event onConfirm: () => void;
  /** 高度不足时仅正文滚动，底部操作栏保持可见。 */
  @Require @BuilderParam content: () => void;

  @Builder
  private actionBar() {
    Row() {
      if (this.dismissText !== null) {
        Button(this.dismissText)
          .height(44)
          .fontSize(16)
          .fontColor($r('app.color.muted'))
          .backgroundColor(Color.Transparent)
          .enabled(this.canDismiss)
          .onClick(this.onDismiss)
      }
      Button(this.confirmText)
        .height(44)
        .fontSize(16)
        .fontColor(this.confirmColor)
        .backgroundColor(Color.Transparent)
        .enabled(this.canConfirm)
        .onClick(this.onConfirm)
    }
    .width('100%')
    .justifyContent(FlexAlign.End)
  }

  build() {
    Column({ space: 12 }) {
      Text(this.title)
        .fontSize(18)
        .fontWeight(FontWeight.Medium)
        .fontColor($r('app.color.ink'))
      Scroll() {
        this.content()
      }
      .flexShrink(1)

      this.actionBar()
    }
    .width('calc(100% - 48vp)')
    .constraintSize({ maxWidth: 320, maxHeight: '90%' })
    .alignItems(HorizontalAlign.Start)
    .padding(
      {
        top: 20,
        left: 20,
        right: 20,
        bottom: 10
      })
    .backgroundColor($r('app.color.surface'))
    .borderRadius(16)
  }
}

@Preview({ title: '通用双按钮弹窗 · 浅色', colorMode: 'light' })
@ComponentV2
struct AppDialogCardLightPreview {
  build() {
    AppDialogCard({
      title: '操作确认',
      confirmText: '确认',
      canConfirm: true
    }) {
      Text('确认执行此操作吗？')
        .fontSize(14)
        .lineHeight(20)
        .fontColor($r('app.color.ink'))
    }
  }
}

@Preview({ title: '单按钮提示弹窗 · 深色', colorMode: 'dark' })
@ComponentV2
struct AppDialogCardSingleButtonDarkPreview {
  build() {
    AppDialogCard({
      title: '关于懒人笔记',
      confirmText: '知道了',
      dismissText: null,
      canConfirm: true
    }) {
      Text('像发消息一样随手记录想法。')
        .fontSize(14)
        .lineHeight(20)
        .fontColor($r('app.color.ink'))
    }
  }
}

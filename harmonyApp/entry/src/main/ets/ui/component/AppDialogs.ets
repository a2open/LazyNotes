import { promptAction, type UIContext } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';

/**
 * 通用原生弹窗窗口宿主，仅负责单窗口生命周期与遮罩、系统返回键关闭控制。
 * 弹窗内容绑定调用方页面的 V2 `@Builder`，打开期间状态变化由 ArkUI 响应式原位刷新并保留输入焦点。
 */
export class AppDialogHost {
  private controller?: promptAction.DialogController;

  /**
   * 打开原生居中弹窗；若当前窗口已打开则直接复用，不重复创建。
   *
   * @param context 当前页面的 UI 上下文。
   * @param builder 弹窗内容构建函数，系统背板透明，由内部 {@link AppDialogCard} 提供圆角卡片样式。
   * @param onDismiss 用户点击遮罩、按系统返回键（在允许关闭时）或打开异常时的回调。
   * @param canDismiss 动态判断是否允许通过遮罩或返回键关闭，默认始终允许；返回 false 时直接拦截关闭请求。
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
    context.getPromptAction().presentCustomDialog(builder, controller, {
      alignment: DialogAlignment.Center,
      backgroundColor: Color.Transparent,
      backgroundBlurStyle: BlurStyle.NONE,
      shadow: { radius: 0, color: Color.Transparent },
      onWillDismiss: () => {
        if (canDismiss()) {
          onDismiss();
        }
      }
    }).catch(() => {
      this.controller = undefined;
      onDismiss();
      hilog.error(0, 'LazyNotes', '无法打开弹窗');
    });
  }

  /** 关闭当前已打开的原生弹窗；未打开时无副作用。 */
  close(): void {
    this.controller?.close();
    this.controller = undefined;
  }
}

/**
 * 通用圆角弹窗卡片容器，供各业务弹窗脱离原生窗口宿主独立实现与预览。
 */
@ComponentV2
export struct AppDialogCard {
  /** 必填的弹窗主标题，按原文提供读屏语义。 */
  @Require @Param title: string;
  /** 必填的主确认按钮文案，同时作为该按钮的无障碍名称。 */
  @Require @Param confirmText: string;
  /** 次操作取消按钮文案，默认显示「取消」；传 null 时隐藏取消按钮（适用于单按钮提示弹窗）。 */
  @Param dismissText: string | null = '取消';
  /** 主确认按钮可用态文本颜色，默认使用主题主色。 */
  @Param confirmColor: ResourceColor = $r('app.color.primary');
  /** 是否允许点击取消按钮，默认为 true；设为 false 时按钮禁用。 */
  @Param canDismiss: boolean = true;
  /** 是否允许点击主确认按钮，默认为 false；设为 false 时按钮禁用。 */
  @Param canConfirm: boolean = false;
  /** 点击或读屏激活取消按钮时触发，未传时不执行操作。 */
  @Event onDismiss: () => void;
  /** 点击或读屏激活主确认按钮时触发，未传时不执行操作。 */
  @Event onConfirm: () => void;
  /** 必填的弹窗正文插槽；长文本或软键盘压缩高度时独立滚动，始终保留底部操作栏。 */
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
    .padding({ top: 20, left: 20, right: 20, bottom: 10 })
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

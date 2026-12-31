import { ViewState } from '../../core/generated/SharedEnums';

/** 按共享状态仅构建当前内容。成功时靠左上，其余状态居中，高度由调用方控制。 */
@ComponentV2
export struct StateLayout {
  /** 必填的展示状态，决定使用哪个内容插槽。 */
  @Require @Param state: ViewState;
  /** 默认填满页面分配的高度，设为 false 时随当前内容收缩，适用于局部区块。 */
  @Param fillsAvailableSpace: boolean = true;
  /** 默认失败态的重试操作，未传时隐藏重试按钮。自定义失败态自行绑定事件。 */
  @Param onRetry: (() => void) | undefined = undefined;
  /** 加载中显示的内容，默认提供带读屏提示的进度指示器。 */
  @BuilderParam loading?: () => void;
  /** 读取失败时显示的内容，默认展示错误提示和可选的重试按钮。 */
  @BuilderParam failure?: () => void;
  /** 读取成功但没有数据时显示的内容，默认提示「暂无内容」。 */
  @BuilderParam empty?: () => void;
  /** 必填的成功态内容，布局、交互与无障碍语义由调用方提供。 */
  @Require @BuilderParam content: () => void;

  build() {
    Stack({ alignContent: this.state === ViewState.Success ? Alignment.TopStart : Alignment.Center }) {
      if (this.state === ViewState.Loading) {
        if (this.loading) {
          this.loading()
        } else {
          StateLoadingView()
        }
      } else if (this.state === ViewState.Failure) {
        if (this.failure) {
          this.failure()
        } else {
          StateFailureView({ onRetry: this.onRetry })
        }
      } else if (this.state === ViewState.Empty) {
        if (this.empty) {
          this.empty()
        } else {
          StateEmptyView({ description: '暂无内容' })
        }
      } else if (this.state === ViewState.Success) {
        this.content()
      }
    }
    .width('100%')
    .height(this.fillsAvailableSpace ? '100%' : LayoutPolicy.wrapContent)
  }
}

/** 默认加载指示器，读屏时提示「加载中」。 */
@ComponentV2
export struct StateLoadingView {
  build() {
    LoadingProgress()
      .width(32)
      .height(32)
      .color($r('app.color.primary'))
      .accessibilityText('加载中')
  }
}

/** 默认读取失败提示，仅在可重试时展示操作。 */
@ComponentV2
export struct StateFailureView {
  /** 点击或通过读屏激活「重试」时触发，未传时只显示失败提示。 */
  @Param onRetry: (() => void) | undefined = undefined;

  build() {
    Column({ space: 8 }) {
      Text(this.onRetry ? '加载失败，点击重试' : '加载失败')
        .fontSize(15)
        .fontColor($r('app.color.error'))
      if (this.onRetry) {
        Button('重试')
          .fontSize(15)
          .height(44)
          .backgroundColor(Color.Transparent)
          .fontColor($r('app.color.primary'))
          .onClick(this.onRetry)
      }
    }
  }
}

/** 空态的装饰图、标题和说明按需展示。 */
@ComponentV2
export struct StateEmptyView {
  /** 可选装饰图，未传时不占位，不参与读屏。 */
  @Param icon: Resource | undefined = undefined;
  /** 空态主标题，未传时隐藏，读屏按原文朗读。 */
  @Param title: string | undefined = undefined;
  /** 辅助说明，未传时隐藏，无标题时作为主要提示朗读。 */
  @Param description: string | undefined = undefined;

  build() {
    Column({ space: 8 }) {
      if (this.icon) {
        Image(this.icon)
          .width(48)
          .height(48)
          .margin({ bottom: 4 })
          .accessibilityLevel('no')
      }
      if (this.title) {
        Text(this.title)
          .fontSize(18)
          .fontWeight(FontWeight.Medium)
          .fontColor($r('app.color.ink'))
          .textAlign(TextAlign.Center)
      }
      if (this.description) {
        Text(this.description)
          .fontSize(this.title ? 14 : 15)
          .fontColor($r('app.color.muted'))
          .textAlign(TextAlign.Center)
      }
    }
  }
}

/** 已有列表内容时在上方展示整行重试按钮。 */
@ComponentV2
export struct ReadErrorBanner {
  /** 读屏和按钮共用的错误提示，默认提示加载失败并可点击重试。 */
  @Param message: string = '加载失败，点击重试';
  /** 重试中禁止重复操作，默认允许点击。 */
  @Param loading: boolean = false;
  /** 点击或读屏激活横幅时触发，未传时不执行操作。 */
  @Event onRetry: () => void;

  build() {
    Button(this.message, { type: ButtonType.Normal })
      .width('100%')
      .fontSize(14)
      .fontColor($r('app.color.error'))
      .backgroundColor($r('app.color.field'))
      .enabled(!this.loading)
      .onClick(this.onRetry)
  }
}

@Builder
function previewContent() {
  Text('周末骑行计划')
    .fontSize(16)
    .fontColor($r('app.color.ink'))
    .padding(16)
}

@Preview({ title: '成功与重试横幅 · 浅色', colorMode: 'light', height: 240 })
@ComponentV2
struct StateLayoutSuccessPreview {
  build() {
    Column() {
      ReadErrorBanner()
      StateLayout({ state: ViewState.Success, content: previewContent })
        .layoutWeight(1)
    }
    .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '默认空态 · 深色', colorMode: 'dark', height: 240 })
@ComponentV2
struct StateLayoutEmptyPreview {
  build() {
    StateLayout({ state: ViewState.Empty, content: previewContent })
      .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '加载与失败重试 · 深色', colorMode: 'dark', height: 360 })
@ComponentV2
struct StateLayoutRetryPreview {
  build() {
    Column() {
      StateLayout({ state: ViewState.Loading, content: previewContent })
        .layoutWeight(1)
      StateLayout({ state: ViewState.Failure, onRetry: () => {}, content: previewContent })
        .layoutWeight(1)
    }
    .backgroundColor($r('app.color.background'))
  }
}

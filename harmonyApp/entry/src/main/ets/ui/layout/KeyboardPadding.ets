import { KeyboardAvoidMode, type UIContext, window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';

/** 键盘避让间距作用的方向：bottom 垫高底部（默认），top 垫高顶部。 */
export type KeyboardPaddingEdge = 'bottom' | 'top';

interface AvoidLockEntry {
  originalMode: KeyboardAvoidMode;
  count: number;
}

/** 按 UIContext 维护活跃锁计数，避免多个浮层交替开关时把原模式覆盖为 NONE。 */
const activeAvoidLocks: Map<UIContext, AvoidLockEntry> = new Map<UIContext, AvoidLockEntry>();

/**
 * 临时切换底层页面的键盘避让模式（默认切为 `KeyboardAvoidMode.NONE`），退出时恢复进入前的原模式。
 * 同一窗口下多个实例共享引用计数，仅在最后一个持有者释放时恢复原模式。
 */
export class KeyboardAvoidLock {
  private uiContext?: UIContext;

  /**
   * 锁定页面键盘避让模式；已持有时重复调用无副作用。
   *
   * @param uiContext 目标窗口的 UI 上下文。
   * @param mode 锁定期间生效的避让模式，默认 `KeyboardAvoidMode.NONE`。
   */
  acquire(uiContext: UIContext, mode: KeyboardAvoidMode = KeyboardAvoidMode.NONE): void {
    if (this.uiContext) {
      return;
    }
    try {
      const existing = activeAvoidLocks.get(uiContext);
      if (existing) {
        existing.count++;
      } else {
        const originalMode = uiContext.getKeyboardAvoidMode();
        activeAvoidLocks.set(uiContext, { originalMode, count: 1 });
      }
      uiContext.setKeyboardAvoidMode(mode);
      this.uiContext = uiContext;
    } catch {
      hilog.warn(0, 'LazyNotes', '无法切换页面键盘避让模式');
    }
  }

  /** 释放当前锁；若为窗口最后一个持有者则恢复原始避让模式，可重复调用。 */
  release(): void {
    const uiContext = this.uiContext;
    if (!uiContext) {
      return;
    }
    this.uiContext = undefined;
    const entry = activeAvoidLocks.get(uiContext);
    if (!entry) {
      return;
    }
    entry.count--;
    if (entry.count > 0) {
      return;
    }
    activeAvoidLocks.delete(uiContext);
    try {
      uiContext.setKeyboardAvoidMode(entry.originalMode);
    } catch {
      hilog.warn(0, 'LazyNotes', '无法恢复页面键盘避让模式');
    }
  }
}

/**
 * 监听当前窗口固定态软键盘高度（vp），并在变化时驱动平滑动画。
 * 优先按 `UIContext.getWindowName()` 精确匹配主窗或子窗，取不到时兜底 `window.getLastWindow`；
 * 可选复用 {@link KeyboardAvoidLock} 在监听期间锁定底层页面避让模式。
 */
@ObservedV2
export class KeyboardHeightObserver {
  /** 当前软键盘高度（vp），未弹出或停止监听时为 0。 */
  @Trace height: number = 0;

  private readonly avoidLock: KeyboardAvoidLock = new KeyboardAvoidLock();
  private targetWindow?: window.Window;
  private uiContext?: UIContext;
  private duration: number = 200;
  private active: boolean = false;
  private session: number = 0;

  private readonly onKeyboardHeightChange = (heightPx: number): void => {
    const context = this.uiContext;
    if (!this.active || !context) {
      return;
    }
    const next = Math.max(0, context.px2vp(heightPx));
    if (next === this.height) {
      return;
    }
    if (this.duration > 0) {
      context.animateTo({ duration: this.duration, curve: Curve.EaseOut }, () => {
        this.height = next;
      });
    } else {
      this.height = next;
    }
  };

  /**
   * 启动当前窗口的软键盘高度监听，重复调用保持幂等。
   *
   * @param uiContext 所在组件或弹窗的 UI 上下文。
   * @param duration 高度变化过渡动画时长（ms），默认 200；传 0 时关闭动画。
   * @param lockPageAvoid 是否在监听期间将页面避让模式临时切为 `NONE`，默认 false；停止时自动恢复原模式。
   */
  start(uiContext: UIContext, duration: number = 200, lockPageAvoid: boolean = false): void {
    if (this.active) {
      return;
    }
    this.active = true;
    this.uiContext = uiContext;
    this.duration = Math.max(0, duration);
    const currentSession = ++this.session;

    if (lockPageAvoid) {
      this.avoidLock.acquire(uiContext);
    }

    try {
      const windowName = uiContext.getWindowName();
      if (windowName) {
        this.attach(window.findWindow(windowName), currentSession);
        return;
      }
      const hostContext = uiContext.getHostContext();
      if (!hostContext) {
        return;
      }
      window.getLastWindow(hostContext)
        .then((win: window.Window) => {
          this.attach(win, currentSession);
        })
        .catch(() => {
          hilog.warn(0, 'LazyNotes', '无法获取当前窗口以监听软键盘高度');
        });
    } catch {
      hilog.warn(0, 'LazyNotes', '无法启动软键盘高度监听');
    }
  }

  /** 停止监听、释放页面避让锁并复位高度，可重复调用。 */
  stop(): void {
    this.session++;
    this.active = false;
    try {
      this.targetWindow?.off('keyboardHeightChange', this.onKeyboardHeightChange);
    } catch {
      // 窗口已销毁时忽略解绑异常。
    }
    this.targetWindow = undefined;
    this.uiContext = undefined;
    this.height = 0;
    this.avoidLock.release();
  }

  private attach(win: window.Window, session: number): void {
    // 异步获取窗口返回前若已停止或重新启动，直接丢弃旧回调。
    if (!this.active || this.session !== session) {
      return;
    }
    try {
      win.on('keyboardHeightChange', this.onKeyboardHeightChange);
      this.targetWindow = win;
    } catch {
      hilog.warn(0, 'LazyNotes', '无法注册软键盘高度监听');
    }
  }
}

/**
 * 通用软键盘避让包装容器：自动托管窗口键盘监听与底层页面避让锁定，按键盘高度为子内容增加动画间距。
 * 配合 `bindSheet` 使用时，将 `SheetOptions.keyboardAvoidMode` 设为 `SheetKeyboardAvoidMode.NONE` 可避免双重避让，
 * 同时默认锁定底层页面避让模式，防止背后的页面跟随软键盘上移。
 */
@ComponentV2
export struct KeyboardPadding {
  /** 避让间距添加方向，默认 `'bottom'`（将底部内容顶到键盘上方）；设为 `'top'` 时加在顶部。 */
  @Param edge: KeyboardPaddingEdge = 'bottom';
  /** 键盘高度变化过渡动画时长（ms），默认 200；设为 0 时直接更新不播放动画。 */
  @Param duration: number = 200;
  /** 是否在挂载期间临时将页面避让模式切为 `NONE` 并在销毁时恢复原模式，默认 true。 */
  @Param lockPageAvoid: boolean = true;
  /** 必填的子内容插槽，高度随子内容自然自适应。 */
  @Require @BuilderParam content: () => void;

  private readonly keyboard: KeyboardHeightObserver = new KeyboardHeightObserver();

  aboutToAppear(): void {
    this.keyboard.start(this.getUIContext(), this.duration, this.lockPageAvoid);
  }

  aboutToDisappear(): void {
    this.keyboard.stop();
  }

  build() {
    Column() {
      this.content()
    }
    .width('100%')
    .padding(this.edge === 'top' ? { top: this.keyboard.height } : { bottom: this.keyboard.height })
  }
}

@Preview({ title: '底部键盘避让容器 · 浅色', colorMode: 'light' })
@ComponentV2
struct KeyboardPaddingLightPreview {
  build() {
    Column() {
      KeyboardPadding() {
        Text('随软键盘自动垫高底部间距')
          .fontSize(15)
          .fontColor($r('app.color.ink'))
          .padding(16)
      }
    }
    .backgroundColor($r('app.color.surface'))
  }
}

@Preview({ title: '顶部键盘避让容器 · 深色', colorMode: 'dark' })
@ComponentV2
struct KeyboardPaddingDarkPreview {
  build() {
    Column() {
      KeyboardPadding({ edge: 'top', duration: 0, lockPageAvoid: false }) {
        Text('随软键盘自动垫高顶部间距')
          .fontSize(15)
          .fontColor($r('app.color.ink'))
          .padding(16)
      }
    }
    .backgroundColor($r('app.color.surface'))
  }
}

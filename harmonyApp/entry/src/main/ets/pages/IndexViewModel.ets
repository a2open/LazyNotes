import type {
  GuestMergeDialogState,
  SessionNavigationState
} from '../../cpp/types/libkn/ffi_export';
import { AppContainer } from '../core/state/AppContainer';
import { BaseViewModel } from '../core/viewmodel/BaseViewModel';

/** 根页面观察本地身份是否就绪、当前会话代次以及登录后的游客笔记合并确认弹窗。 */
@ObservedV2
export class IndexViewModel extends BaseViewModel {
  /** 未就绪或已关闭时为空；游客会话已就绪，仅 sessionKey 为空。 */
  @Trace session: SessionNavigationState | null = null;
  /** 登录后检测到本机游客笔记时的确认弹窗状态，为空时不展示。 */
  @Trace guestMergeDialog: GuestMergeDialogState | null = null;
  private readonly container: AppContainer;

  constructor(container: AppContainer = AppContainer.guest()) {
    super();
    this.container = container;
  }

  protected observe(): void {
    const navigation = this.container.observeSessionNavigation((session: SessionNavigationState) => {
      this.session = session.isSessionReady ? session : null;
    });
    if (!navigation) {
      this.session = { isSessionReady: true, sessionKey: null };
      return;
    }
    this.collect(navigation);
    const mergeDialog = this.container.observeGuestMergeDialog((dialog: GuestMergeDialogState | null) => {
      this.guestMergeDialog = dialog;
    });
    if (mergeDialog) {
      this.collect(mergeDialog);
    }
  }

  /** 防止已失效的入口回调在账号状态变化后仍打开认证页。 */
  canOpenAuth(): boolean {
    return this.session !== null && this.container.accountStore?.canOpenAuth() === true;
  }

  /** 确认将本机全部游客笔记迁入当前账号空间。 */
  confirmGuestMerge(): void {
    this.container.accountStore?.confirmGuestMerge();
  }

  /** 暂不合并，保留游客笔记在本机游客空间。 */
  dismissGuestMerge(): void {
    this.container.accountStore?.dismissGuestMerge();
  }

  /** 根页面销毁时停止接收会话与弹窗变化。 */
  close(): void {
    this.stopObserving();
    this.session = null;
    this.guestMergeDialog = null;
  }
}

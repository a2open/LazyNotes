import kn from 'libkn.so';
import type {
  FlowSubscription,
  GuestMergeDialogState,
  SessionNavigationState
} from '../../cpp/types/libkn/ffi_export';

/** 根页面观察本地身份是否就绪、当前会话代次以及登录后的游客笔记合并确认弹窗。 */
@ObservedV2
export class IndexViewModel {
  /** 未就绪或已关闭时为空；游客会话已就绪，仅 sessionKey 为空。 */
  @Trace session: SessionNavigationState | null = null;
  /** 登录后检测到本机游客笔记时的确认弹窗状态，为空时不展示。 */
  @Trace guestMergeDialog: GuestMergeDialogState | null = null;

  private subscription: FlowSubscription | null = null;
  private mergeSubscription: FlowSubscription | null = null;

  /** 开始订阅会话与游客合并弹窗状态，重复调用保持幂等。 */
  open(): void {
    if (this.subscription) {
      return;
    }
    this.subscription = kn.observeSessionNavigation((session: SessionNavigationState) => {
      this.session = session.isSessionReady ? session : null;
    });
    this.mergeSubscription = kn.observeGuestMergeDialog((dialog: GuestMergeDialogState | null) => {
      this.guestMergeDialog = dialog;
    });
  }

  /** 防止已失效的入口回调在账号状态变化后仍打开认证页。 */
  canOpenAuth(): boolean {
    return this.session !== null && kn.canOpenAuth();
  }

  /** 确认将本机全部游客笔记迁入当前账号空间。 */
  confirmGuestMerge(): void {
    kn.confirmGuestMerge();
  }

  /** 暂不合并，保留游客笔记在本机游客空间。 */
  dismissGuestMerge(): void {
    kn.dismissGuestMerge();
  }

  /** 根页面销毁时停止接收会话与弹窗变化。 */
  close(): void {
    this.subscription?.cancel();
    this.subscription = null;
    this.mergeSubscription?.cancel();
    this.mergeSubscription = null;
    this.session = null;
    this.guestMergeDialog = null;
  }
}

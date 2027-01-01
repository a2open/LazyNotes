import kn from 'libkn.so';
import type { FlowSubscription, SessionNavigationState } from '../../cpp/types/libkn/ffi_export';

/** 根页面观察本地身份是否就绪以及当前会话代次。 */
@ObservedV2
export class IndexViewModel {
  /** 未就绪或已关闭时为空；游客会话已就绪，仅 sessionKey 为空。 */
  @Trace session: SessionNavigationState | null = null;

  private subscription: FlowSubscription | null = null;

  /** 开始订阅会话状态，重复调用保持幂等。 */
  open(): void {
    if (this.subscription) {
      return;
    }
    this.subscription = kn.observeSessionNavigation((session: SessionNavigationState) => {
      this.session = session.isSessionReady ? session : null;
    });
  }

  /** 防止已失效的入口回调在账号状态变化后仍打开认证页。 */
  canOpenAuth(): boolean {
    return this.session !== null && kn.canOpenAuth();
  }

  /** 根页面销毁时停止接收会话变化。 */
  close(): void {
    this.subscription?.cancel();
    this.subscription = null;
    this.session = null;
  }
}

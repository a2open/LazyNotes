import kn from 'libkn.so';
import type { FlowSubscription, ProfileStats, ProfileStore } from '../../../cpp/types/libkn/ffi_export';

/** 页面独占游客主页会话。只观察统计，统计口径和读取重试由共享层处理。 */
@ObservedV2
export class ProfileViewModel {
  /** 首次订阅前为 null，首帧后直接使用共享层的不可变统计。 */
  @Trace stats: ProfileStats | null = null;
  private store?: ProfileStore;
  private subscription?: FlowSubscription;

  /** 首次显示时创建会话，恢复时只重新订阅当前统计。 */
  open(dir: string): void {
    if (this.subscription) {
      return;
    }
    if (!this.store) {
      this.store = kn.createProfileStore(dir);
    }
    this.subscription = kn.observeProfileStats(this.store, (stats: ProfileStats): void => {
      this.stats = stats;
    });
  }

  /** 读取失败时在原会话中重试。 */
  retryStats(): void {
    this.store?.retryStats();
  }

  /** 隐藏期间停止向页面交付统计。 */
  hide(): void {
    this.subscription?.cancel();
    this.subscription = undefined;
  }

  /** 出栈时释放会话，同时结束底层数据库观察。 */
  close(): void {
    this.hide();
    this.store?.close();
    this.store = undefined;
    this.stats = null;
  }
}

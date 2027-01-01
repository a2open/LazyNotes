import kn from 'libkn.so';
import type {
  FlowSubscription, ProfileIdentity, ProfileStats, ProfileStore
} from '../../../cpp/types/libkn/ffi_export';

/** 页面独占主页会话，身份、统计和读取重试由共享层处理。 */
@ObservedV2
export class ProfileViewModel {
  /** 首次订阅前为 null，首帧后直接使用共享层的不可变统计。 */
  @Trace stats: ProfileStats | null = null;
  /** 仅接受共享会话的身份，登录邮箱不从表单草稿读取。 */
  @Trace identity: ProfileIdentity | null = null;
  private store?: ProfileStore;
  private subscription?: FlowSubscription;

  /** 首次显示时创建会话，恢复时只重新订阅当前状态。 */
  open(): void {
    if (this.subscription) {
      return;
    }
    if (!this.store) {
      this.store = kn.createProfileStore();
    }
    this.subscription = kn.observeProfile(this.store, (stats: ProfileStats, identity: ProfileIdentity): void => {
      this.identity = identity;
      this.stats = stats;
    });
  }

  /** 读取失败时在原会话中重试。 */
  retryStats(): void {
    this.store?.retryStats();
  }

  /** 隐藏期间停止向页面交付状态。 */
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
    this.identity = null;
  }
}

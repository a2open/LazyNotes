import type { FlowSubscription } from '../../../cpp/types/libkn/ffi_export';
import { SubscriptionBag } from './SubscriptionBag';

/**
 * 统一管理 ViewModel 的状态订阅生命周期。
 * 子类只需实现 observe() 并通过 collect() 注册共享层 FlowSubscription。
 */
export abstract class BaseViewModel {
  private readonly subscriptions: SubscriptionBag = new SubscriptionBag();

  /** 当前是否处于活跃订阅期间。 */
  protected get isObserving(): boolean {
    return this.subscriptions.isActive;
  }

  /** 开始或恢复订阅，已激活时保持幂等。 */
  startObserving(): void {
    if (this.subscriptions.isActive) {
      return;
    }
    this.observe();
  }

  /** 暂停订阅并释放全部订阅句柄，重复调用保持幂等。 */
  stopObserving(): void {
    this.subscriptions.cancelAll();
  }

  /** 在 observe() 内登记单条订阅，由 stopObserving() 统一取消。 */
  protected collect(subscription: FlowSubscription): void {
    this.subscriptions.add(subscription);
  }

  /** 子类实现具体的共享层订阅注册，仅在未激活时由 startObserving() 调用。 */
  protected abstract observe(): void;
}

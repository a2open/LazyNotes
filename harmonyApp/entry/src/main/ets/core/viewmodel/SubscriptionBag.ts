import type { FlowSubscription } from '../../../cpp/types/libkn/ffi_export';

/** 集中管理同一生命周期内的一组 FlowSubscription，统一取消并避免残留引用。 */
export class SubscriptionBag {
  private items: FlowSubscription[] = [];

  /** 当前是否存在尚未取消的订阅。 */
  get isActive(): boolean {
    return this.items.length > 0;
  }

  /** 注册一个或多个订阅句柄，由 cancelAll 统一释放。 */
  add(...subscriptions: FlowSubscription[]): void {
    for (const subscription of subscriptions) {
      this.items.push(subscription);
    }
  }

  /** 取消并清空全部已注册订阅，重复调用保持幂等；取消后可继续复用。 */
  cancelAll(): void {
    const active = this.items;
    this.items = [];
    for (const subscription of active) {
      subscription.cancel();
    }
  }
}

import { BusinessError, commonEventManager } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';

/** 仅在页面可见期间监听系统时区变化。 */
export class TimeZoneObserver {
  private subscriber?: commonEventManager.CommonEventSubscriber;

  /** 重复显示不重复注册，监听失败时仍可在页面恢复时校准时间。 */
  start(onChange: () => void): void {
    if (this.subscriber) {
      return;
    }
    try {
      const subscriber = commonEventManager.createSubscriberSync({
        events: [commonEventManager.Support.COMMON_EVENT_TIMEZONE_CHANGED]
      });
      commonEventManager.subscribe(subscriber, (error: BusinessError): void => {
        // 退订后排队中的回调可能晚于下一次显示。
        if (this.subscriber !== subscriber) {
          return;
        }
        if (error) {
          hilog.warn(0, 'LazyNotes', '时区监听失败');
          return;
        }
        onChange();
      });
      this.subscriber = subscriber;
    } catch {
      hilog.warn(0, 'LazyNotes', '无法注册时区监听');
    }
  }

  /** 页面隐藏或销毁时释放监听，可重复调用。 */
  stop(): void {
    const subscriber = this.subscriber;
    if (!subscriber) {
      return;
    }
    this.subscriber = undefined;
    try {
      commonEventManager.unsubscribe(subscriber);
    } catch {
      hilog.warn(0, 'LazyNotes', '无法取消时区监听');
    }
  }
}

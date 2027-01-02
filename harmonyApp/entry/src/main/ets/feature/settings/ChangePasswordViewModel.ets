import kn from 'libkn.so';
import type { ChangePasswordState, ChangePasswordStore } from '../../../cpp/types/libkn/ffi_export';
import { AppContainer } from '../../core/state/AppContainer';
import { SubscriptionBag } from '../../core/viewmodel/SubscriptionBag';

/** 仅在改密弹窗打开期间持有共享表单。密码和验证码留在输入组件。 */
@ObservedV2
export class ChangePasswordViewModel {
  /** 空值表示没有弹窗，后台退订期间保留最后一帧。 */
  @Trace state: ChangePasswordState | null = null;
  private readonly container: AppContainer;
  private store?: ChangePasswordStore;
  private readonly subscriptions: SubscriptionBag = new SubscriptionBag();

  constructor(container: AppContainer = AppContainer.guest()) {
    this.container = container;
  }

  open(): void {
    if (!this.store) {
      const created = this.container.createChangePassword();
      if (created) {
        this.store = created;
        this.resume();
      }
    }
  }

  /** 页面重新显示时只恢复已有的弹窗。 */
  resume(): void {
    if (this.store && !this.subscriptions.isActive) {
      this.subscriptions.add(kn.observeChangePassword(this.store, (state: ChangePasswordState) => {
        this.state = state;
      }));
    }
  }

  sendCode(): void {
    this.store?.sendCode();
  }

  /** 密码保留原始空格，校验和重复提交拦截由共享层处理。 */
  submit(old: string, password: string, confirmation: string, code: string): void {
    this.store?.submit(old, password, confirmation, code);
  }

  hide(): void {
    this.subscriptions.cancelAll();
  }

  /** 弹窗关闭或页面销毁时取消在途任务。 */
  close(): void {
    this.hide();
    this.store?.close();
    this.store = undefined;
    this.state = null;
  }
}

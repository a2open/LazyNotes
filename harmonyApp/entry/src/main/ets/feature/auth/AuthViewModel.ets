import kn from 'libkn.so';
import { AuthMode, parseAuthMode } from '../../core/generated/SharedEnums';
import type { AuthState, AuthStore, FlowSubscription } from '../../../cpp/types/libkn/ffi_export';

/** 页面独占一个共享表单，验证码会话、倒计时和提交互斥由 AuthStore 管理。 */
@ObservedV2
export class AuthViewModel {
  /** 只持有当前快照，出栈时释放包含密码和验证码的引用。 */
  @Trace state: AuthState | null = null;
  private store?: AuthStore;
  private subscription?: FlowSubscription;

  /** 首次可见时创建表单，恢复时获取最新快照。 */
  open(): void {
    if (this.subscription) {
      return;
    }
    if (!this.store) {
      this.store = kn.createAuthStore();
    }
    this.subscription = kn.observeAuth(this.store, (state: AuthState) => {
      this.state = state;
    });
  }

  /** 切换登录或注册，取消在途的发码请求。 */
  switchMode(): void {
    this.store?.switchMode();
  }

  /** 修改邮箱后共享层检查验证码是否仍然有效。 */
  updateEmail(value: string): void {
    this.store?.updateEmail(value);
  }

  /** 保留密码中的空白，提交前由共享层校验。 */
  updatePassword(value: string): void {
    this.store?.updatePassword(value);
  }

  /** 将验证码作为文本传入，保留前导零。 */
  updateVerificationCode(value: string): void {
    this.store?.updateVerificationCode(value);
  }

  /** 注册昵称可以留空，由共享层校验长度。 */
  updateNickname(value: string): void {
    this.store?.updateNickname(value);
  }

  /** 仅向仍可编辑的注册表单移交选图结果。 */
  replaceAvatar(path: string): boolean {
    if (!this.store || !this.state?.inputsEnabled || parseAuthMode(this.state.mode) !== AuthMode.Register) {
      return false;
    }
    this.store.replaceAvatar(path);
    return true;
  }

  /** 回收未提交的注册头像。 */
  clearAvatar(): void {
    this.store?.clearAvatar();
  }

  /** 请求注册验证码或在倒计时结束后重发。 */
  sendVerificationCode(): void {
    this.store?.sendVerificationCode();
  }

  /** 键盘和按钮共用当前快照的提交条件。 */
  submit(): void {
    if (this.state?.canSubmit) {
      this.store?.submit();
    }
  }

  /** 进入后台时保留表单和倒计时，仅停止界面订阅。 */
  hide(): void {
    this.subscription?.cancel();
    this.subscription = undefined;
  }

  /** 出栈时释放表单，应用级账号会话继续存活。 */
  close(): void {
    this.hide();
    this.store?.close();
    this.store = undefined;
    this.state = null;
  }
}

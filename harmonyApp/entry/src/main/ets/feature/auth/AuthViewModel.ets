import kn from 'libkn.so';
import { AppContainer } from '../../core/state/AppContainer';
import { BaseViewModel } from '../../core/viewmodel/BaseViewModel';
import { AuthMode, parseAuthMode } from '../../core/generated/SharedEnums';
import type { AuthState, AuthStore } from '../../../cpp/types/libkn/ffi_export';

/** 页面独占一个共享表单，验证码会话、倒计时和提交互斥由 AuthStore 管理。 */
@ObservedV2
export class AuthViewModel extends BaseViewModel {
  /** 当前表单快照，构造时由 Store 初值初始化。 */
  @Trace state: AuthState;
  private readonly store: AuthStore;

  /** 构造时创建共享表单会话。 */
  constructor(container: AppContainer = AppContainer.guest()) {
    super();
    this.store = container.createAuthStore();
    this.state = this.store.snapshot;
  }

  protected observe(): void {
    this.collect(kn.observeAuth(this.store, (state: AuthState) => {
      this.state = state;
    }));
  }

  /** 切换登录或注册，取消在途的发码请求。 */
  switchMode(): void {
    this.store.switchMode();
  }

  /** 修改邮箱后共享层检查验证码是否仍然有效。 */
  updateEmail(value: string): void {
    this.store.updateEmail(value);
  }

  /** 保留密码中的空白，提交前由共享层校验。 */
  updatePassword(value: string): void {
    this.store.updatePassword(value);
  }

  /** 将验证码作为文本传入，保留前导零。 */
  updateVerificationCode(value: string): void {
    this.store.updateVerificationCode(value);
  }

  /** 注册昵称可以留空，由共享层校验长度。 */
  updateNickname(value: string): void {
    this.store.updateNickname(value);
  }

  /** 仅向仍可编辑的注册表单移交选图结果。 */
  replaceAvatar(path: string): boolean {
    // 系统选图期间页面可能已退订，返回时重新确认共享层的编辑权限。
    const snapshot = this.store.snapshot;
    if (!snapshot.inputsEnabled || parseAuthMode(snapshot.mode) !== AuthMode.Register) {
      return false;
    }
    this.store.replaceAvatar(path);
    return true;
  }

  /** 回收未提交的注册头像。 */
  clearAvatar(): void {
    this.store.clearAvatar();
  }

  /** 请求注册验证码或在倒计时结束后重发。 */
  sendVerificationCode(): void {
    this.store.sendVerificationCode();
  }

  /** 键盘和按钮共用当前快照的提交条件。 */
  submit(): void {
    if (this.isObserving && this.state.canSubmit) {
      this.store.submit();
    }
  }

  /** 出栈时释放表单，应用级账号会话继续存活。 */
  close(): void {
    this.stopObserving();
    this.store.close();
  }
}

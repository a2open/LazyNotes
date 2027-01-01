import kn from 'libkn.so';
import type {
  FlowSubscription, ProfileState, ProfileStore
} from '../../../cpp/types/libkn/ffi_export';

/** 页面独占主页会话，身份、统计和读取重试由共享层处理。 */
@ObservedV2
export class ProfileViewModel {
  /** 首帧前和出栈后为空，已保存身份和编辑草稿都来自同一快照。 */
  @Trace state: ProfileState | null = null;
  private readonly observeStats: boolean;
  private store?: ProfileStore;
  private subscription?: FlowSubscription;

  /** 个人信息页关闭统计订阅，避免与栈中的主页重复查询。 */
  constructor(observeStats: boolean = true) {
    this.observeStats = observeStats;
  }

  /** 首次显示时创建会话，恢复时只重新订阅当前状态。 */
  open(): void {
    if (this.subscription) {
      return;
    }
    if (!this.store) {
      this.store = kn.createProfileStore(this.observeStats);
    }
    this.subscription = kn.observeProfile(this.store, (state: ProfileState): void => {
      this.state = state;
    });
  }

  /** 读取失败时在原会话中重试。 */
  retryStats(): void {
    this.store?.retryStats();
  }

  /** 打开编辑器，初值由共享层读取已保存昵称。 */
  openNicknameEditor(): void {
    this.store?.openNicknameEditor();
  }

  /** 原样传递输入，字素计数由共享层处理。 */
  updateNicknameDraft(value: string): void {
    this.store?.updateNicknameDraft(value);
  }

  /** 取消未提交的修改。 */
  dismissNicknameEditor(): void {
    this.store?.dismissNicknameEditor();
  }

  /** 保存时允许留空以恢复默认称呼。 */
  saveNickname(): void {
    this.store?.saveNickname();
  }

  /** 选图返回时只向仍可编辑的页面移交临时文件。 */
  replaceAvatar(path: string): boolean {
    // 系统选图期间页面可能已退订，先检查共享层此刻的编辑权限。
    const current = this.store?.snapshot;
    if (!this.store || !current?.canEditProfile || current.nicknameDraft != null) {
      return false;
    }
    this.store.replaceAvatar(path);
    return true;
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
    this.state = null;
  }
}

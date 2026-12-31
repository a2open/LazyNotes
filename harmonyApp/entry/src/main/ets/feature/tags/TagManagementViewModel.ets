import kn from 'libkn.so';
import type {
  FlowSubscription, TagItem, TagManagementState, TagManagementStore
} from '../../../cpp/types/libkn/ffi_export';
import { parseViewState, ViewState } from '../../core/generated/SharedEnums';

/** 页面独占游客标签会话，计数和读取恢复均由共享层处理。 */
@ObservedV2
export class TagManagementViewModel {
  /** 原生不可变快照，首帧前和关闭后为 null。 */
  @Trace state: TagManagementState | null = null;
  /** 只在共享列表变化时跨语言读取数组。 */
  @Trace tags: TagItem[] = [];
  private store?: TagManagementStore;
  private subscription?: FlowSubscription;

  /** 首帧前显示加载状态，后续以共享层判定为准。 */
  @Computed
  get viewState(): ViewState {
    return parseViewState(this.state?.viewState) ?? ViewState.Loading;
  }

  /** 首次显示创建会话，恢复时订阅同一会话的最新快照。 */
  open(): void {
    if (this.subscription) {
      return;
    }
    if (!this.store) {
      this.store = kn.createTagManagementStore();
    }
    this.subscription = kn.observeTagManagement(this.store, (next: TagManagementState): void => {
      if (!this.state || !next.sharesTagsWith(this.state)) {
        this.tags = next.tags;
      }
      this.state = next;
    });
  }

  /** 在原会话重试，已有标签保持可见。 */
  retryRead(): void {
    this.store?.retryRead();
  }

  /** 页面隐藏时暂停接收快照。 */
  hide(): void {
    this.subscription?.cancel();
    this.subscription = undefined;
  }

  /** 出栈时结束数据库观察并释放列表。 */
  close(): void {
    this.hide();
    this.store?.close();
    this.store = undefined;
    this.state = null;
    this.tags = [];
  }
}

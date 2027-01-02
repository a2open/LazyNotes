import kn from 'libkn.so';
import type {
  TagItem, TagManagementDialog, TagManagementState, TagManagementStore
} from '../../../cpp/types/libkn/ffi_export';
import { AppContainer } from '../../core/state/AppContainer';
import { BaseViewModel } from '../../core/viewmodel/BaseViewModel';
import {
  parseTagDialogKind, parseTagError, parseViewState, type TagDialogKind, type TagError, ViewState
} from '../../core/generated/SharedEnums';

/** 页面独占当前空间的标签会话，计数和读取恢复均由共享层处理。 */
@ObservedV2
export class TagManagementViewModel extends BaseViewModel {
  /** 原生不可变快照，构造时由 Store 初值初始化。 */
  @Trace state: TagManagementState;
  /** 只在共享列表变化时跨语言读取数组。 */
  @Trace tags: TagItem[];
  private readonly store: TagManagementStore;

  /** 构造时创建当前空间的标签会话。 */
  constructor(container: AppContainer = AppContainer.guest()) {
    super();
    this.store = container.createTagManagementStore();
    this.state = this.store.snapshot;
    this.tags = this.state.tags;
  }

  /** 首帧前显示加载状态，后续以共享层判定为准。 */
  @Computed
  get viewState(): ViewState {
    return parseViewState(this.state.viewState) ?? ViewState.Loading;
  }

  /** 每个快照只读取一次原生弹窗引用，空值表示关闭。 */
  @Computed
  get dialog(): TagManagementDialog | null {
    return this.state.dialog;
  }

  /** 当前打开的弹窗类型，空值表示无弹窗。 */
  @Computed
  get dialogKind(): TagDialogKind | null {
    return parseTagDialogKind(this.dialog?.kind);
  }

  /** 原生枚举通过名称转换，弹窗切换时不沿用上次的错误。 */
  @Computed
  get error(): TagError | null {
    return parseTagError(this.state.error);
  }

  protected observe(): void {
    this.collect(kn.observeTagManagement(this.store, (next: TagManagementState): void => {
      if (!next.sharesTagsWith(this.state)) {
        this.tags = next.tags;
      }
      this.state = next;
    }));
  }

  /** 在原会话重试，已有标签保持可见。 */
  retryRead(): void {
    this.store.retryRead();
  }

  /** 由共享层按 ID 取当前名称作为初始输入。 */
  requestRename(id: string): void {
    this.store.requestRename(id);
  }

  /** 保留原始输入，提交时由共享层统一校验。 */
  updateRenameInput(name: string): void {
    this.store.updateName(name);
  }

  /** 固定本次删除的关联数量，发生变化时需要再次确认。 */
  requestDelete(id: string): void {
    this.store.requestDelete(id);
  }

  /** 取消当前弹窗，写入期间由共享层拒绝关闭。 */
  dismissDialog(): void {
    this.store.dismiss();
  }

  /** 提交弹窗中的新名称。 */
  confirmRename(): void {
    this.store.confirmRename();
  }

  /** 按弹窗中展示的数量提交删除。 */
  confirmDelete(): void {
    this.store.confirmDelete();
  }

  /** 出栈时结束数据库观察并释放列表。 */
  close(): void {
    this.stopObserving();
    this.store.close();
    this.tags = [];
  }
}

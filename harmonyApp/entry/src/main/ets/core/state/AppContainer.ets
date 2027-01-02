import kn from 'libkn.so';
import type {
  AccountStore,
  AuthStore,
  ChangePasswordStore,
  FlowSubscription,
  GuestMergeDialogState,
  NoteTagEditorStore,
  ProfileIdentity,
  ProfileStore,
  SearchStore,
  SessionNavigationState,
  TagManagementStore,
  TimelineStore
} from '../../../cpp/types/libkn/ffi_export';

/**
 * 进程级应用依赖容器：集中持有 `AccountStore`，并为各页面模型提供统一的共享 Store 工厂与账号订阅入口。
 */
export class AppContainer {
  /** 进程级账号会话协调器；未启用账号或预览/测试环境为空（按游客模式运行）。 */
  readonly accountStore: AccountStore | null;

  constructor(accountStore: AccountStore | null = null) {
    this.accountStore = accountStore;
  }

  /** 返回无账号会话的游客容器，供默认参数、预览与单测使用。 */
  static guest(): AppContainer {
    return new AppContainer(null);
  }

  createTimelineStore(replaceDraft: (text: string) => void): TimelineStore {
    return kn.createTimelineStore(this.accountStore, replaceDraft);
  }

  createProfileStore(observeStats: boolean = true, observeExitDialogs: boolean = true): ProfileStore {
    return kn.createProfileStore(this.accountStore, observeStats, observeExitDialogs);
  }

  createAuthStore(): AuthStore {
    return kn.createAuthStore(this.accountStore);
  }

  createSearchStore(initialTagId: string | null = null): SearchStore {
    return kn.createSearchStore(this.accountStore, initialTagId);
  }

  createTagManagementStore(): TagManagementStore {
    return kn.createTagManagementStore(this.accountStore);
  }

  createNoteTagEditorStore(noteId: string): NoteTagEditorStore {
    return kn.createNoteTagEditorStore(this.accountStore, noteId);
  }

  createChangePassword(): ChangePasswordStore | null {
    return this.accountStore ? this.accountStore.createChangePassword() : null;
  }

  observeSessionNavigation(observer: (session: SessionNavigationState) => void): FlowSubscription | null {
    return this.accountStore ? kn.observeSessionNavigation(this.accountStore, observer) : null;
  }

  observeGuestMergeDialog(observer: (dialog: GuestMergeDialogState | null) => void): FlowSubscription | null {
    return this.accountStore ? kn.observeGuestMergeDialog(this.accountStore, observer) : null;
  }

  observeAccountIdentity(observer: (identity: ProfileIdentity) => void): FlowSubscription | null {
    return this.accountStore ? kn.observeAccountIdentity(this.accountStore, observer) : null;
  }

  /** 释放进程级依赖资源。 */
  close(): void {
    this.accountStore?.close();
  }
}

let activeContainer: AppContainer | null = null;

/** 由 EntryAbility 在初始化共享层后登记进程级容器，销毁时传 null 释放引用。 */
export function setAppContainer(container: AppContainer | null): void {
  activeContainer = container;
}

/** 根页面读取应用入口创建的进程级容器；预览或未初始化宿主返回游客容器。 */
export function getAppContainer(): AppContainer {
  return activeContainer ?? AppContainer.guest();
}

import kn from 'libkn.so';
import type {
  AccountStore,
  AuthStore,
  ChangePasswordStore,
  FlowSubscription,
  NoteTagEditorStore,
  ProfileIdentity,
  ProfileStore,
  SearchStore,
  TagManagementStore,
  TimelineStore
} from '../../../cpp/types/libkn/ffi_export';

/**
 * 进程级应用依赖容器：私有封装 `AccountStore`，
 * 仅向业务页面与 ViewModel 暴露只读账号摘要、资料观察与共享 Store 工厂，隔离根级生命周期和全局弹窗能力。
 */
export class AppContainer {
  private readonly accountStore: AccountStore | null;

  constructor(accountStore: AccountStore | null = null) {
    this.accountStore = accountStore;
  }

  /** 返回无账号会话的游客容器，供默认参数、预览与单测使用。 */
  static guest(): AppContainer {
    return new AppContainer(null);
  }

  /** 当前构建是否已配置有效的云端认证环境，用于控制登录/注册入口显隐。 */
  get isAuthConfigured(): boolean {
    return this.accountStore?.isConfigured === true;
  }

  /** 当前是否存在可用账号协调器以支持打开改密流程。 */
  get canChangePassword(): boolean {
    return this.accountStore !== null;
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

  observeAccountIdentity(observer: (identity: ProfileIdentity) => void): FlowSubscription | null {
    return this.accountStore ? kn.observeAccountIdentity(this.accountStore, observer) : null;
  }
}

/** 仅用于 EntryAbility 与根页面 Index 之间传递的根级会话句柄；业务页面仅接收 `container`。 */
export interface AppRootSession {
  readonly accountStore: AccountStore | null;
  readonly container: AppContainer;
}

let activeRootSession: AppRootSession | null = null;

/** 由 EntryAbility 在初始化共享层后登记根级会话与依赖容器，销毁时传 null 释放引用。 */
export function setAppRootSession(session: AppRootSession | null): void {
  activeRootSession = session;
}

/** 根页面读取应用入口创建的根级会话句柄；预览或未初始化宿主回退到纯游客会话。 */
export function getAppRootSession(): AppRootSession {
  return activeRootSession ?? { accountStore: null, container: AppContainer.guest() };
}

import { AppDestination } from './AppDestination';

/** 绑定到特定会话代次的导航句柄，切号后旧页面的迟到回调自动失效。 */
export interface SessionNavigator {
  /** 单例压入目标页；栈中已存在同名页时移到栈顶复用。 */
  open(destination: AppDestination, param?: Object | null): void;
  /** 弹出当前栈顶页。 */
  pop(): void;
  /** 退回时间线并交付一次性结果。 */
  popToTimeline(result: Object): void;
}

/**
 * 应用根导航器：持有唯一 `NavPathStack`，统一管理会话代次重置、单例跳转与路由准入拦截。
 * 切换账号或退出登录时清空旧栈并递增代次，无需销毁重建外层 `Navigation` 容器。
 */
export class AppNavigator {
  readonly paths: NavPathStack = new NavPathStack();
  private readonly canOpenAuth: () => boolean;
  private generation: number = 0;
  private activeSessionKey: string | null | undefined = undefined;

  constructor(canOpenAuth: () => boolean) {
    this.canOpenAuth = canOpenAuth;
  }

  /**
   * 按会话键同步导航栈：首次就绪初始化首页，同代次续期保留页面与草稿，换代次清空旧栈并重建首页。
   *
   * @param sessionKey 当前会话隔离键，游客为 `null`。
   */
  syncSession(sessionKey: string | null): void {
    if (this.activeSessionKey === sessionKey) {
      return;
    }
    this.activeSessionKey = sessionKey;
    this.generation++;
    this.paths.clear(false);
    this.paths.pushPath({ name: AppDestination.Timeline }, false);
  }

  /** 清空导航栈并使既有会话句柄失效，用于导航容器销毁时释放状态。 */
  clear(): void {
    this.activeSessionKey = undefined;
    this.generation++;
    this.paths.clear(false);
  }

  /** 生成绑定当前会话代次的导航句柄，供目标页构建时注入。 */
  currentScope(): SessionNavigator {
    return new ScopedSessionNavigator(this, this.generation);
  }

  /** @internal 供代次句柄委托调用。 */
  openInGeneration(token: number, destination: AppDestination, param?: Object | null): void {
    if (this.generation !== token) {
      return;
    }
    // 在入栈前拦截已失效的认证入口，避免推入空壳目标页。
    if (destination === AppDestination.Auth && !this.canOpenAuth()) {
      return;
    }
    this.paths.pushPath(
      { name: destination, param: param ?? null },
      { launchMode: LaunchMode.MOVE_TO_TOP_SINGLETON }
    );
  }

  /** @internal 供代次句柄委托调用。 */
  popInGeneration(token: number): void {
    if (this.generation === token) {
      this.paths.pop();
    }
  }

  /** @internal 供代次句柄委托调用。 */
  popToTimelineInGeneration(token: number, result: Object): void {
    if (this.generation === token) {
      this.paths.popToName(AppDestination.Timeline, result);
    }
  }
}

class ScopedSessionNavigator implements SessionNavigator {
  private readonly owner: AppNavigator;
  private readonly token: number;

  constructor(owner: AppNavigator, token: number) {
    this.owner = owner;
    this.token = token;
  }

  open(destination: AppDestination, param?: Object | null): void {
    this.owner.openInGeneration(this.token, destination, param);
  }

  pop(): void {
    this.owner.popInGeneration(this.token);
  }

  popToTimeline(result: Object): void {
    this.owner.popToTimelineInGeneration(this.token, result);
  }
}

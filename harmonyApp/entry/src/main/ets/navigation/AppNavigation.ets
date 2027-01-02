import { AppContainer } from '../core/state/AppContainer';
import { AuthRoute } from '../feature/auth/AuthRoute';
import { ProfileInfoRoute } from '../feature/profile/ProfileInfoRoute';
import { ProfileRoute } from '../feature/profile/ProfileRoute';
import { SearchRoute } from '../feature/search/SearchRoute';
import type { SelectedNoteResult } from '../feature/search/SelectedNoteResult';
import { AccountSecurityRoute } from '../feature/settings/AccountSecurityRoute';
import { SettingsRoute } from '../feature/settings/SettingsRoute';
import { TagManagementRoute } from '../feature/tags/TagManagementRoute';
import { TimelineRoute } from '../feature/timeline/TimelineRoute';
import { AppDestination } from './AppDestination';
import { AppNavigator, type SessionNavigator } from './AppNavigator';

/** 目标页构建上下文，打包当前会话代次的导航句柄、进程级依赖容器与原始路由参数。 */
interface RouteContext {
  readonly navigator: SessionNavigator;
  readonly container: AppContainer;
  readonly param: Object | null | undefined;
}

type RouteBuilder = WrappedBuilder<[RouteContext]>;

@Builder
function timelineDestination(ctx: RouteContext) {
  TimelineRoute({
    container: ctx.container,
    onOpenSearch: (id: string | null) => ctx.navigator.open(AppDestination.Search, id),
    onOpenProfile: () => ctx.navigator.open(AppDestination.Profile)
  })
}

@Builder
function profileDestination(ctx: RouteContext) {
  ProfileRoute({
    container: ctx.container,
    onOpenProfileInfo: () => ctx.navigator.open(AppDestination.ProfileInfo),
    onOpenSettings: () => ctx.navigator.open(AppDestination.Settings),
    onOpenAuth: () => ctx.navigator.open(AppDestination.Auth),
    onBack: () => ctx.navigator.pop(),
    onOpenSearch: () => ctx.navigator.open(AppDestination.Search),
    onOpenTagManagement: () => ctx.navigator.open(AppDestination.TagManagement)
  })
}

@Builder
function profileInfoDestination(ctx: RouteContext) {
  ProfileInfoRoute({ container: ctx.container, onBack: () => ctx.navigator.pop() })
}

@Builder
function settingsDestination(ctx: RouteContext) {
  SettingsRoute({
    container: ctx.container,
    onBack: () => ctx.navigator.pop(),
    onOpenAccountSecurity: () => ctx.navigator.open(AppDestination.AccountSecurity)
  })
}

@Builder
function accountSecurityDestination(ctx: RouteContext) {
  AccountSecurityRoute({ container: ctx.container, onBack: () => ctx.navigator.pop() })
}

@Builder
function authDestination(ctx: RouteContext) {
  AuthRoute({ container: ctx.container, onBack: () => ctx.navigator.pop() })
}

@Builder
function searchDestination(ctx: RouteContext) {
  SearchRoute({
    container: ctx.container,
    initialTagId: typeof ctx.param === 'string' ? ctx.param : null,
    onBack: () => ctx.navigator.pop(),
    onFinishToTimeline: (result: SelectedNoteResult) => ctx.navigator.popToTimeline(result)
  })
}

@Builder
function tagManagementDestination(ctx: RouteContext) {
  TagManagementRoute({
    container: ctx.container,
    onBack: () => ctx.navigator.pop(),
    onOpenTagSearch: (id: string) => ctx.navigator.open(AppDestination.Search, id)
  })
}

/** 静态路由分发注册表，按路由名称 O(1) 映射至各业务页面构建器。 */
const routeBuilders: Map<string, RouteBuilder> = new Map<string, RouteBuilder>([
  [AppDestination.Timeline, wrapBuilder(timelineDestination)],
  [AppDestination.Profile, wrapBuilder(profileDestination)],
  [AppDestination.ProfileInfo, wrapBuilder(profileInfoDestination)],
  [AppDestination.Settings, wrapBuilder(settingsDestination)],
  [AppDestination.AccountSecurity, wrapBuilder(accountSecurityDestination)],
  [AppDestination.Auth, wrapBuilder(authDestination)],
  [AppDestination.Search, wrapBuilder(searchDestination)],
  [AppDestination.TagManagement, wrapBuilder(tagManagementDestination)]
]);

@Builder
function renderDestination(builder: RouteBuilder | undefined, ctx: RouteContext) {
  if (builder) {
    builder.builder(ctx)
  }
}

/** 应用根导航容器：持有唯一 `Navigation` 与导航器，响应会话键切换并分发目标页。 */
@ComponentV2
export struct AppNavigation {
  /** 当前会话隔离键，游客为 `null`；变更时清空旧栈并重建首页。 */
  @Param sessionKey: string | null = null;
  /** 进程级应用依赖容器，默认提供游客容器。 */
  @Param container: AppContainer = AppContainer.guest();
  /** 打开认证页前的实时准入校验，由根模型提供。 */
  @Event canOpenAuth: () => boolean = () => false;

  private readonly navigator: AppNavigator = new AppNavigator(() => this.canOpenAuth());

  aboutToAppear(): void {
    this.navigator.syncSession(this.sessionKey);
  }

  aboutToDisappear(): void {
    this.navigator.clear();
  }

  @Monitor('sessionKey')
  private onSessionKeyChanged(): void {
    this.navigator.syncSession(this.sessionKey);
  }

  @Builder
  private destination(name: string, param: Object | null | undefined) {
    renderDestination(routeBuilders.get(name), {
      navigator: this.navigator.currentScope(),
      container: this.container,
      param
    })
  }

  build() {
    Navigation(this.navigator.paths) {
    }
    .mode(NavigationMode.Stack)
    .hideNavBar(true)
    .navDestination(this.destination)
  }
}

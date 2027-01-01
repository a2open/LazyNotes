import { KeyboardAvoidMode } from '@kit.ArkUI';
import kn from 'libkn.so';
import type { FlowSubscription, SessionNavigationState } from '../../cpp/types/libkn/ffi_export';
import { AuthRoute } from '../feature/auth/AuthRoute';
import { ProfileInfoRoute } from '../feature/profile/ProfileInfoRoute';
import { ProfileRoute } from '../feature/profile/ProfileRoute';
import { SearchRoute } from '../feature/search/SearchRoute';
import type { SelectedNoteResult } from '../feature/search/SelectedNoteResult';
import { TagManagementRoute } from '../feature/tags/TagManagementRoute';
import { TimelineRoute } from '../feature/timeline/TimelineRoute';
import { AppDestination } from './AppDestination';

/** 每个会话独占一个导航栈，认证成功后旧页面和草稿随栈一起释放。 */
@ComponentV2
struct SessionNavigationHost {
  /** 只有账号会话可进入个人信息。 */
  @Param signedIn: boolean = false;
  /** 仅已配置环境的游客可打开登录页。 */
  @Param canOpenAuth: boolean = false;
  private readonly paths: NavPathStack = new NavPathStack();

  aboutToAppear(): void {
    this.paths.pushPath({ name: AppDestination.Timeline }, false);
  }

  private open(name: AppDestination, param: string | null = null): void {
    this.paths.pushPath(
      { name, param },
      { launchMode: LaunchMode.MOVE_TO_TOP_SINGLETON }
    );
  }

  @Builder
  destination(name: string, param: string | null) {
    if (name === AppDestination.Timeline) {
      TimelineRoute({
        onOpenSearch: (id: string | null) => this.open(AppDestination.Search, id),
        onOpenProfile: () => this.open(AppDestination.Profile)
      })
    } else if (name === AppDestination.Profile) {
      ProfileRoute({
        onOpenProfileInfo: this.signedIn ? () => this.open(AppDestination.ProfileInfo) : undefined,
        onOpenAuth: this.canOpenAuth ? () => this.open(AppDestination.Auth) : undefined,
        onBack: () => this.paths.pop(),
        onOpenSearch: () => this.open(AppDestination.Search),
        onOpenTagManagement: () => this.open(AppDestination.TagManagement)
      })
    } else if (name === AppDestination.ProfileInfo && this.signedIn) {
      ProfileInfoRoute({ onBack: () => this.paths.pop() })
    } else if (name === AppDestination.Auth && this.canOpenAuth) {
      AuthRoute({ onBack: () => this.paths.pop() })
    } else if (name === AppDestination.Search) {
      SearchRoute({
        initialTagId: param,
        onBack: () => this.paths.pop(),
        onFinishToTimeline: (result: SelectedNoteResult) => this.paths.popToName(AppDestination.Timeline, result)
      })
    } else if (name === AppDestination.TagManagement) {
      TagManagementRoute({
        onBack: () => this.paths.pop(),
        onOpenTagSearch: (id: string) => this.open(AppDestination.Search, id)
      })
    }
  }

  build() {
    Navigation(this.paths) {
    }
    .mode(NavigationMode.Stack)
    .hideNavBar(true)
    .navDestination(this.destination)
  }
}

@Entry
@ComponentV2
struct Index {
  /** 等本地身份就绪后再创建首页，避免短暂打开错误的笔记空间。 */
  @Local private session: SessionNavigationState | null = null;
  private subscription?: FlowSubscription;

  aboutToAppear(): void {
    this.getUIContext().setKeyboardAvoidMode(KeyboardAvoidMode.RESIZE);
    this.subscription = kn.observeSessionNavigation((session: SessionNavigationState) => {
      this.session = session;
    });
  }

  aboutToDisappear(): void {
    this.subscription?.cancel();
    this.subscription = undefined;
  }

  build() {
    Stack() {
      if (this.session?.isSessionReady) {
        // 续期沿用原键，重新登录同一个账号也必须重建时间线。
        ForEach([this.session.sessionKey ?? 'guest'], (key: string) => {
          SessionNavigationHost({ signedIn: key !== 'guest', canOpenAuth: key === 'guest' && kn.isAuthConfigured() })
        }, (key: string) => key)
      }
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
  }
}

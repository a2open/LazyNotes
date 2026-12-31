import { KeyboardAvoidMode } from '@kit.ArkUI';
import { ProfileRoute } from '../feature/profile/ProfileRoute';
import { TagManagementRoute } from '../feature/tags/TagManagementRoute';
import { TimelineRoute } from '../feature/timeline/TimelineRoute';
import { AppDestination } from './AppDestination';

@Entry
@ComponentV2
struct Index {
  private readonly paths: NavPathStack = new NavPathStack();

  aboutToAppear(): void {
    // 键盘只压缩列表可用高度，避免整页上移遮住标题和短列表。
    this.getUIContext()
      .setKeyboardAvoidMode(KeyboardAvoidMode.RESIZE);
    this.paths.pushPath({ name: AppDestination.Timeline }, false);
  }

  private open(name: AppDestination): void {
    this.paths.pushPath(
      { name },
      { launchMode: LaunchMode.MOVE_TO_TOP_SINGLETON }
    );
  }

  @Builder
  destination(name: string) {
    if (name === AppDestination.Timeline) {
      TimelineRoute({ onOpenProfile: () => this.open(AppDestination.Profile) })
    } else if (name === AppDestination.Profile) {
      ProfileRoute({
        onBack: () => this.paths.pop(),
        onOpenTagManagement: () => this.open(AppDestination.TagManagement)
      })
    } else if (name === AppDestination.TagManagement) {
      TagManagementRoute({ onBack: () => this.paths.pop() })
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

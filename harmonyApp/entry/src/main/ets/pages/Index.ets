import { KeyboardAvoidMode } from '@kit.ArkUI';
import { ProfileRoute } from '../feature/profile/ProfileRoute';
import { SearchRoute } from '../feature/search/SearchRoute';
import type { SelectedNoteResult } from '../feature/search/SelectedNoteResult';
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
        onBack: () => this.paths.pop(),
        onOpenSearch: () => this.open(AppDestination.Search),
        onOpenTagManagement: () => this.open(AppDestination.TagManagement)
      })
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

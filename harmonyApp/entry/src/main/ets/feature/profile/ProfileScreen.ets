import { ActionRow } from '../../ui/component/ActionRow';
import { ProfileHeaderCard } from './components/ProfileHeaderCard';
import { type ProfileActions, type ProfileMenu, resolveProfileMenu } from './ProfileActions';

/** 游客个人主页。只展示传入的本地统计，不创建会话或读取数据库。 */
@ComponentV2
export struct ProfileScreen {
  /** 已保存的游客笔记数。 */
  @Require @Param noteCount: number;
  /** 游客笔记关联的标签数。 */
  @Require @Param tagCount: number;
  /** 返回与各个可用入口的回调。 */
  @Require @Param actions: ProfileActions;

  /** 仅在入口回调变化时重新生成菜单，统计刷新时复用。 */
  @Computed
  get menu(): ProfileMenu {
    return resolveProfileMenu(() => this.actions);
  }

  @Builder
  profileTopBar() {
    Stack({ alignContent: Alignment.Start }) {
      Text('个人主页')
        .width('100%')
        .textAlign(TextAlign.Center)
        .fontColor($r('app.color.ink'))
        .fontSize(17)
        .fontWeight(600)
      Button({ type: ButtonType.Normal }) {
        SymbolGlyph($r('sys.symbol.chevron_left'))
          .fontSize(20)
          .fontColor([$r('app.color.ink')])
      }
      .width(44)
      .height(44)
      .margin({ left: 6 })
      .borderRadius(8)
      .backgroundColor(Color.Transparent)
      .accessibilityText('返回')
      .onClick(this.menu.onBack)
    }
    .width('100%')
    // 用最小高度保留标题栏尺寸，避免固定高度限制背景向状态栏扩展。
    .constraintSize({ minHeight: 54 })
    .backgroundColor($r('app.color.surface'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.TOP])

    Divider()
      .strokeWidth(0.5)
      .color($r('app.color.divider'))
  }

  @Builder
  profileContentEntries() {
    Column() {
      if (this.menu.onOpenSearch) {
        ActionRow({
          title: '查看聊天记录',
          leadingIcon: $r('app.media.search'),
          onAction: this.menu.onOpenSearch
        })
      }
      if (this.menu.showContentDivider) {
        Divider()
          .strokeWidth(0.5)
          .color($r('app.color.divider'))
          .margin({ left: 53 })
      }
      if (this.menu.onOpenTagManagement) {
        ActionRow({
          title: '标签管理',
          leadingIcon: $r('app.media.tag'),
          onAction: this.menu.onOpenTagManagement
        })
      }
    }
    .backgroundColor($r('app.color.field'))
  }

  build() {
    Column() {
      this.profileTopBar()
      Scroll() {
        Column({ space: 12 }) {
          ProfileHeaderCard({ noteCount: this.noteCount, tagCount: this.tagCount })
          if (this.menu.onOpenAuth) {
            ActionRow({ title: '登录/注册', onAction: this.menu.onOpenAuth })
          }
          if (this.menu.showContentEntries) {
            this.profileContentEntries()
          }
          if (this.menu.onOpenSettings) {
            ActionRow({ title: '设置', onAction: this.menu.onOpenSettings })
          }
        }
        .width('100%')
        .padding({ top: 12, bottom: 24 })
      }
      .align(Alignment.Top)
      .layoutWeight(1)
    }
    .width('100%')
    .height('100%')
    .backgroundColor($r('app.color.background'))
    .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.BOTTOM])
  }
}

// 只在预览中提供全部入口，便于和 Android、iOS 的游客主页对照。
const previewActions: ProfileActions = {
  onBack: () => {
  },
  onOpenAuth: () => {
  },
  onOpenSearch: () => {
  },
  onOpenTagManagement: () => {
  },
  onOpenSettings: () => {
  }
};

@Preview({ title: '游客主页 · 浅色', colorMode: 'light' })
@ComponentV2
struct ProfileGuestLightPreview {
  build() {
    ProfileScreen({ noteCount: 3, tagCount: 2, actions: previewActions })
  }
}

@Preview({ title: '游客主页 · 深色', colorMode: 'dark' })
@ComponentV2
struct ProfileGuestDarkPreview {
  build() {
    ProfileScreen({ noteCount: 3, tagCount: 2, actions: previewActions })
  }
}

@Preview({ title: '游客主页 · 零计数', colorMode: 'light' })
@ComponentV2
struct ProfileGuestZeroPreview {
  build() {
    ProfileScreen({ noteCount: 0, tagCount: 0, actions: previewActions })
  }
}

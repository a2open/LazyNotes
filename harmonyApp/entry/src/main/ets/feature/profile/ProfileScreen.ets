import type { ProfileIdentity, ProfileStats } from '../../../cpp/types/libkn/ffi_export';
import { ActionRow } from '../../ui/component/ActionRow';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ProfileHeaderCard } from './components/ProfileHeaderCard';
import type { ProfileActions } from './ProfileActions';

/** 个人主页。只展示传入的身份和本地统计，不创建会话或读取数据库。 */
@ComponentV2
export struct ProfileScreen {
  /** 首帧前或游客预览时使用默认身份。 */
  @Param identity: ProfileIdentity | null = null;
  /** 当前空间已保存笔记和关联标签的统计，首帧前为 null。 */
  @Require @Param stats: ProfileStats | null;
  /** 统计读取失败时手动重试。 */
  @Event onRetryStats: () => void;
  /** 未提供回调的入口隐藏。操作行复用时，点击再读取当前回调。 */
  @Require @Param actions: ProfileActions;

  @Builder
  profileContentEntries() {
    Column() {
      if (this.actions.onOpenSearch) {
        ActionRow({
          title: '查看聊天记录',
          leadingIcon: $r('app.media.search'),
          onAction: () => this.actions.onOpenSearch?.()
        })
      }
      if (this.actions.onOpenSearch && this.actions.onOpenTagManagement) {
        Divider()
          .strokeWidth(0.5)
          .color($r('app.color.divider'))
          .margin({ left: 53 })
      }
      if (this.actions.onOpenTagManagement) {
        ActionRow({
          title: '标签管理',
          leadingIcon: $r('app.media.tag'),
          onAction: () => this.actions.onOpenTagManagement?.()
        })
      }
    }
    .backgroundColor($r('app.color.field'))
  }

  build() {
    Column() {
      PageTopBar({ title: '个人主页', onBack: () => this.actions.onBack() })
      Scroll() {
        Column({ space: 12 }) {
          ProfileHeaderCard({
            avatarPath: this.identity?.avatarPath ?? undefined,
            onOpenProfileInfo: this.identity?.signedIn ? this.actions.onOpenProfileInfo : undefined,
            displayName: this.identity?.displayName ?? '懒人',
            subtitle: this.identity?.subtitle ?? '游客 · 仅在本机记录',
            stats: this.stats,
            onRetryStats: this.onRetryStats
          })
          if (this.actions.onRequestDeleteAccount) {
            ActionRow({ title: '继续清理注销账号', onAction: () => this.actions.onRequestDeleteAccount?.() })
          } else if (this.actions.onReauthenticate && this.identity?.signedIn) {
            ActionRow({ title: '重新登录', trailingText: '会话已失效', onAction: () => this.actions.onReauthenticate?.() })
          } else if (this.actions.onOpenAuth && !this.identity?.signedIn) {
            ActionRow({ title: '登录/注册', onAction: () => this.actions.onOpenAuth?.() })
          }
          if (this.actions.onOpenSearch || this.actions.onOpenTagManagement) {
            this.profileContentEntries()
          }
          if (this.actions.onOpenSettings) {
            ActionRow({ title: '设置', onAction: () => this.actions.onOpenSettings?.() })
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
const previewStats: ProfileStats = { noteCount: 3, tagCount: 2, loading: false, readFailed: false };
const previewActions: ProfileActions = {
  onBack: () => {
  },
  onOpenProfileInfo: () => {},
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
    ProfileScreen({ stats: previewStats, actions: previewActions })
  }
}

@Preview({ title: '游客主页 · 深色', colorMode: 'dark' })
@ComponentV2
struct ProfileGuestDarkPreview {
  build() {
    ProfileScreen({ stats: previewStats, actions: previewActions })
  }
}

@Preview({ title: '游客主页 · 零计数', colorMode: 'light' })
@ComponentV2
struct ProfileGuestZeroPreview {
  build() {
    ProfileScreen({
      stats: { noteCount: 0, tagCount: 0, loading: false, readFailed: false },
      actions: { onBack: () => {} }
    })
  }
}

@Preview({ title: '登录后个人主页', colorMode: 'dark' })
@ComponentV2
struct ProfileSignedInPreview {
  build() {
    ProfileScreen({
      stats: previewStats,
      identity: {
        signedIn: true, displayName: '小满', subtitle: 'xiaoman@example.com', email: 'xiaoman@example.com',
        avatarPath: null, timelineTitle: '小满', nicknameSummary: '小满'
      },
      actions: previewActions
    })
  }
}

@Preview({ title: '本机清理中断 · 游客主页', colorMode: 'light' })
@ComponentV2
struct ProfileCleanupPreview {
  build() {
    ProfileScreen({ stats: previewStats, actions: { onBack: () => {}, onRequestDeleteAccount: () => {} } })
  }
}

import type { ProfileIdentity, ProfileStats } from '../../../cpp/types/libkn/ffi_export';
import { ProfileError, ProfileSyncStatus } from '../../core/generated/SharedEnums';
import { ActionRow } from '../../ui/component/ActionRow';
import { PageTopBar } from '../../ui/component/PageTopBar';
import { ProfileHeaderCard } from './components/ProfileHeaderCard';
import type { ProfileActions } from './ProfileActions';

/** 将共享层同步状态映射为个人主页右侧摘要文案，与 Android / iOS 保持一致。 */
export function profileSyncStatusLabel(status: ProfileSyncStatus | null): string {
  switch (status) {
    case ProfileSyncStatus.Syncing:
      return '同步中…';
    case ProfileSyncStatus.Offline:
      return '离线';
    case ProfileSyncStatus.Failed:
      return '同步失败';
    case ProfileSyncStatus.ContentRejected:
      return '请检查标签或正文';
    case ProfileSyncStatus.Conflict:
      return '同步异常，操作冲突';
    case ProfileSyncStatus.ReauthenticationRequired:
      return '请重新登录';
    default:
      return '已同步';
  }
}

/** 个人主页。只展示传入的身份、同步状态和本地统计，不创建会话或读取数据库。 */
@ComponentV2
export struct ProfileScreen {
  /** 首帧前或游客预览时使用默认身份。 */
  @Param identity: ProfileIdentity | null = null;
  /** 当前空间已保存笔记和关联标签的统计，首帧前为 null。 */
  @Require @Param stats: ProfileStats | null;
  /** 当前账号同步状态，首帧前或游客态为空。 */
  @Param syncStatus: ProfileSyncStatus | null = null;
  /** 最近一次可展示的主页错误，仅同步不可用在此处提示。 */
  @Param error: ProfileError | null = null;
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

  @Builder
  signedInSyncEntries() {
    if (this.actions.onReauthenticate && this.syncStatus === ProfileSyncStatus.ReauthenticationRequired) {
      ActionRow({
        title: '重新登录',
        trailingText: '会话已失效',
        onAction: () => this.actions.onReauthenticate?.()
      })
    }
    if (this.actions.onRequestManualSync) {
      ActionRow({
        title: this.syncStatus === ProfileSyncStatus.Failed ? '重试同步' : '手动同步',
        trailingText: profileSyncStatusLabel(this.syncStatus),
        actionEnabled: this.syncStatus !== ProfileSyncStatus.Syncing,
        onAction: () => this.actions.onRequestManualSync?.()
      })
    }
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
          if (this.error === ProfileError.SyncUnavailable) {
            Text('当前不可同步，请检查网络或重新登录')
              .width('100%')
              .fontSize(13)
              .fontColor($r('app.color.error'))
              .padding({ left: 17, right: 17 })
          }
          if (this.actions.onRequestDeleteAccount) {
            ActionRow({ title: '继续清理注销账号', onAction: () => this.actions.onRequestDeleteAccount?.() })
          } else if (this.identity?.signedIn) {
            this.signedInSyncEntries()
          } else if (this.actions.onOpenAuth) {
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

// 只在预览中提供全部入口，便于和 Android、iOS 的游客与已登录主页对照。
const previewStats: ProfileStats = { noteCount: 3, tagCount: 2, loading: false, readFailed: false };
const previewIdentity: ProfileIdentity = {
  signedIn: true,
  displayName: '小满',
  subtitle: 'xiaoman@example.com',
  email: 'xiaoman@example.com',
  avatarPath: null,
  timelineTitle: '小满',
  nicknameSummary: '小满'
};
const previewActions: ProfileActions = {
  onBack: () => {},
  onOpenProfileInfo: () => {},
  onOpenAuth: () => {},
  onReauthenticate: () => {},
  onRequestManualSync: () => {},
  onOpenSearch: () => {},
  onOpenTagManagement: () => {},
  onOpenSettings: () => {}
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

@Preview({ title: '已登录 · 已同步浅色', colorMode: 'light' })
@ComponentV2
struct ProfileSignedInLightPreview {
  build() {
    ProfileScreen({
      stats: previewStats,
      identity: previewIdentity,
      syncStatus: ProfileSyncStatus.Idle,
      actions: previewActions
    })
  }
}

@Preview({ title: '已登录 · 同步中深色', colorMode: 'dark' })
@ComponentV2
struct ProfileSyncingDarkPreview {
  build() {
    ProfileScreen({
      stats: previewStats,
      identity: previewIdentity,
      syncStatus: ProfileSyncStatus.Syncing,
      actions: previewActions
    })
  }
}

@Preview({ title: '已登录 · 同步失败浅色', colorMode: 'light' })
@ComponentV2
struct ProfileSyncFailedLightPreview {
  build() {
    ProfileScreen({
      stats: previewStats,
      identity: previewIdentity,
      syncStatus: ProfileSyncStatus.Failed,
      actions: previewActions
    })
  }
}

@Preview({ title: '已登录 · 会话失效深色', colorMode: 'dark' })
@ComponentV2
struct ProfileReauthDarkPreview {
  build() {
    ProfileScreen({
      stats: previewStats,
      identity: previewIdentity,
      syncStatus: ProfileSyncStatus.ReauthenticationRequired,
      error: ProfileError.SyncUnavailable,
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

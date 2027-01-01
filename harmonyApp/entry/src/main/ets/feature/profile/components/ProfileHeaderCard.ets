import type { ProfileStats } from '../../../../cpp/types/libkn/ffi_export';
import { UserAvatar } from '../../../ui/component/UserAvatar';

/** 已登录的身份行可进入个人信息，统计和重试独立响应。 */
@ComponentV2
export struct ProfileHeaderCard {
  /** 空地址或加载失败时显示默认头像。 */
  @Param avatarPath: string | undefined = undefined;
  /** 未提供时隐藏箭头并禁用身份行跳转。 */
  @Param onOpenProfileInfo: (() => void) | undefined = undefined;
  @Param displayName: string = '懒人';
  /** 登录后展示只读邮箱，游客展示本机记录说明。 */
  @Param subtitle: string = '游客 · 仅在本机记录';
  /** 当前空间已保存笔记和关联标签的统计，首帧前为 null。 */
  @Require @Param stats: ProfileStats | null;
  /** 统计读取失败时手动重试。 */
  @Event onRetryStats: () => void;

  @Builder
  profileStatsRow() {
    Row() {
      if (!this.stats || this.stats.loading) {
        Text('统计加载中…')
          .fontSize(14)
          .fontColor($r('app.color.muted'))
      } else if (this.stats.readFailed) {
        Text('统计读取失败')
          .fontSize(14)
          .fontColor($r('app.color.error'))
        Blank()
        Button('重试', { type: ButtonType.Normal })
          .height(44)
          .fontSize(14)
          .fontColor($r('app.color.primary'))
          .backgroundColor(Color.Transparent)
          .onClick(this.onRetryStats)
      } else {
        Text(`${this.stats.noteCount} 条笔记`)
          .fontSize(14)
          .fontColor($r('app.color.ink'))
        Blank()
        Text(`${this.stats.tagCount} 个标签`)
          .fontSize(14)
          .fontColor($r('app.color.ink'))
      }
    }
    .width('100%')
    .constraintSize({ minHeight: 44 })
    .padding({ left: 17, right: 17 })
  }

  build() {
    Column() {
      Row({ space: 14 }) {
        UserAvatar({ avatarPath: this.avatarPath, avatarSize: 52, cornerRadius: 8, contentDescription: '用户头像' })
        Column({ space: 3 }) {
          Text(this.displayName)
            .fontSize(18)
            .fontWeight(600)
            .fontColor($r('app.color.ink'))
          Text(this.subtitle)
            .maxLines(2)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .fontSize(13)
            .fontColor($r('app.color.muted'))
        }
        .alignItems(HorizontalAlign.Start)
        .layoutWeight(1)
        if (this.onOpenProfileInfo) {
          SymbolGlyph($r('sys.symbol.chevron_right'))
            .fontSize(16)
            .fontColor([$r('app.color.muted')])
        }
      }
      .width('100%')
      .accessibilityGroup(true)
      .accessibilityText(this.displayName + '，' + this.subtitle + (this.onOpenProfileInfo ? '，个人信息' : ''))
      .onClick(this.onOpenProfileInfo)
      .padding({ left: 17, right: 17, top: 16, bottom: 16 })
      Divider()
        .strokeWidth(0.5)
        .color($r('app.color.divider'))
        .margin({ left: 17 })
      this.profileStatsRow()
    }
    .width('100%')
    .backgroundColor($r('app.color.field'))
  }
}

@Preview({ title: '游客身份与统计', colorMode: 'light' })
@ComponentV2
struct ProfileHeaderCardLightPreview {
  build() {
    ProfileHeaderCard({ stats: { noteCount: 3, tagCount: 2, loading: false, readFailed: false } })
  }
}

@Preview({ title: '游客零计数', colorMode: 'dark' })
@ComponentV2
struct ProfileHeaderCardDarkPreview {
  build() {
    ProfileHeaderCard({ stats: { noteCount: 0, tagCount: 0, loading: false, readFailed: false } })
  }
}

@Preview({ title: '游客统计加载中', colorMode: 'light' })
@ComponentV2
struct ProfileHeaderCardLoadingPreview {
  build() {
    ProfileHeaderCard({ stats: null })
  }
}

@Preview({ title: '游客统计读取失败', colorMode: 'dark' })
@ComponentV2
struct ProfileHeaderCardFailedPreview {
  build() {
    ProfileHeaderCard({ stats: { noteCount: 0, tagCount: 0, loading: false, readFailed: true } })
  }
}

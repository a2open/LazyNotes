import { UserAvatar } from '../../../ui/component/UserAvatar';

/** 游客身份卡片。默认称呼只用于个人主页，身份行不进入资料编辑。 */
@ComponentV2
export struct ProfileHeaderCard {
  /** 游客空间已保存的笔记数，零条时仍显示统计。 */
  @Require @Param noteCount: number;
  /** 仍有关联笔记的标签数。 */
  @Require @Param tagCount: number;

  build() {
    Column() {
      Row({ space: 14 }) {
        UserAvatar({ avatarSize: 52, cornerRadius: 8, contentDescription: '用户头像' })
        Column({ space: 3 }) {
          Text('懒人')
            .fontSize(18)
            .fontWeight(600)
            .fontColor($r('app.color.ink'))
          Text('游客 · 仅在本机记录')
            .fontSize(13)
            .fontColor($r('app.color.muted'))
        }
        .alignItems(HorizontalAlign.Start)
        .layoutWeight(1)
      }
      .width('100%')
      .padding({ left: 17, right: 17, top: 16, bottom: 16 })
      Divider()
        .strokeWidth(0.5)
        .color($r('app.color.divider'))
        .margin({ left: 17 })
      Row() {
        Text(`${this.noteCount} 条笔记`)
          .fontSize(14)
          .fontColor($r('app.color.ink'))
        Blank()
        Text(`${this.tagCount} 个标签`)
          .fontSize(14)
          .fontColor($r('app.color.ink'))
      }
      .width('100%')
      .padding({ left: 17, right: 17, top: 12, bottom: 12 })
    }
    .width('100%')
    .backgroundColor($r('app.color.field'))
  }
}

@Preview({ title: '游客身份与统计', colorMode: 'light' })
@ComponentV2
struct ProfileHeaderCardLightPreview {
  build() {
    ProfileHeaderCard({ noteCount: 3, tagCount: 2 })
  }
}

@Preview({ title: '游客零计数', colorMode: 'dark' })
@ComponentV2
struct ProfileHeaderCardDarkPreview {
  build() {
    ProfileHeaderCard({ noteCount: 0, tagCount: 0 })
  }
}

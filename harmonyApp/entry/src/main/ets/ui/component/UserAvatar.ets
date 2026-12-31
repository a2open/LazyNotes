import { AppImage } from './AppImage';

/** 方形圆角头像。空来源、加载中和失败时保持同一尺寸的默认人像。 */
@ComponentV2
export struct UserAvatar {
  /** 本地头像路径或远程签名链接，未传时显示内置头像。 */
  @Param avatarPath: string | undefined = undefined;
  /** 头像边长，默认与时间线一致为 39 vp。 */
  @Param avatarSize: number = 39;
  /** 圆角半径，默认 6 vp。 */
  @Param cornerRadius: number = 6;
  /** 无障碍描述，默认不单独朗读装饰性头像。 */
  @Param contentDescription: string = '';

  build() {
    AppImage({
      source: this.avatarPath,
      placeholder: $r('app.media.avatar_default'),
      contentDescription: this.contentDescription
    })
      .width(this.avatarSize)
      .height(this.avatarSize)
      .borderRadius(this.cornerRadius)
      .clip(true)
      .backgroundColor($r('app.color.avatar'))
  }
}

@Preview({ title: '默认头像与尺寸', colorMode: 'light' })
@ComponentV2
struct UserAvatarLightPreview {
  build() {
    Row({ space: 12 }) {
      UserAvatar({ avatarSize: 30 })
      UserAvatar()
      UserAvatar({ avatarSize: 52, cornerRadius: 8 })
    }
    .padding(16)
    .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '空白头像回退', colorMode: 'dark' })
@ComponentV2
struct UserAvatarDarkPreview {
  build() {
    Row({ space: 12 }) {
      UserAvatar({ avatarPath: ' ' })
      UserAvatar({ avatarPath: 'invalid://preview', avatarSize: 52, cornerRadius: 8 })
    }
    .padding(16)
    .backgroundColor($r('app.color.background'))
  }
}

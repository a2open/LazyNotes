import { CacheStrategy, DownSamplingStrategy, ImageKnifeComponentV2, ImageKnifeOptionV2 } from '@ohos/imageknifepro';
import { resolveImageSource } from '../../core/image/AppImageSource';

/** 本地与网络图片共用的展示组件。由父布局指定尺寸，按显示区域降采样。 */
@ComponentV2
export struct AppImage {
  /** 本地绝对路径、file URI 或 HTTP(S) 地址。未传或为空白时不发起请求。 */
  @Param source: string | undefined = undefined;
  /** 空来源、加载中和失败时使用的内置资源。未传时留空。 */
  @Param placeholder: Resource | undefined = undefined;
  /** 主图默认等比裁剪铺满，设为 Contain 时完整显示。 */
  @Param contentFit: ImageFit = ImageFit.Cover;
  /** 无障碍描述。默认作为装饰图，不重复朗读父组件内容。 */
  @Param contentDescription: string = '';

  /** 仅在图片来源或展示选项变化时重建请求，避免父组件刷新时重复加载。 */
  @Computed
  get request(): ImageKnifeOptionV2 | undefined {
    const image = resolveImageSource(this.source);
    if (!image) {
      return undefined;
    }
    const option = new ImageKnifeOptionV2();
    option.loadSrc = image.loadSrc;
    option.signature = image.signature;
    option.placeholderSrc = this.placeholder;
    option.errorSrc = this.placeholder;
    option.placeholderObjectFit = ImageFit.Contain;
    option.errorObjectFit = ImageFit.Contain;
    option.objectFit = this.contentFit;
    option.downSampling = this.contentFit === ImageFit.Cover ?
      DownSamplingStrategy.AT_LEAST : DownSamplingStrategy.FIT_CENTER_QUALITY;
    option.writeCacheStrategy = image.loadSrc.startsWith('file:') ? CacheStrategy.MEMORY : CacheStrategy.DEFAULT;
    return option;
  }

  build() {
    Stack() {
      if (this.request) {
        ImageKnifeComponentV2({ imageKnifeOption: this.request })
          .width('100%')
          .height('100%')
      } else if (this.placeholder) {
        Image(this.placeholder)
          .objectFit(ImageFit.Contain)
          .width('100%')
          .height('100%')
      }
    }
    .width('100%')
    .height('100%')
    .accessibilityGroup(true)
    .accessibilityText(this.contentDescription)
    .accessibilityLevel(this.contentDescription ? 'yes' : 'no-hide-descendants')
  }
}

@Preview({ title: '图片占位', colorMode: 'light' })
@ComponentV2
struct AppImageLightPreview {
  build() {
    Row({ space: 12 }) {
      AppImage({ placeholder: $r('app.media.timeline_empty') })
        .width(48)
        .height(48)
      AppImage()
        .width(64)
        .height(48)
        .backgroundColor($r('app.color.avatar'))
    }
    .padding(16)
    .backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '无效图片回退', colorMode: 'dark' })
@ComponentV2
struct AppImageDarkPreview {
  build() {
    Row() {
      AppImage({ source: 'invalid://preview', placeholder: $r('app.media.timeline_empty') })
        .width(64)
        .height(48)
    }
    .padding(16)
    .backgroundColor($r('app.color.background'))
  }
}

import { CacheStrategy, DownSamplingStrategy, ImageKnifeComponent, ImageKnifeOption } from '@ohos/imageknifepro';
import { resolveImageSource } from '../../core/image/AppImageSource';

/** 本地与网络图片共用的展示组件。由父布局指定尺寸，按显示区域降采样。 */
@Component
export struct AppImage {
  /** 本地绝对路径、file URI 或 HTTP(S) 地址。未传或为空白时不发起请求。 */
  @Prop @Watch('updateRequest') source: string | undefined = undefined;
  /** 空来源、加载中和失败时使用的内置资源。未传时留空。 */
  @Prop @Watch('updateRequest') placeholder: Resource | undefined = undefined;
  /** 主图默认等比裁剪铺满，设为 Contain 时完整显示。 */
  @Prop @Watch('updateRequest') contentFit: ImageFit = ImageFit.Cover;
  /** 无障碍描述。默认作为装饰图，不重复朗读父组件内容。 */
  @Prop contentDescription: string = '';
  /** 仅在图片来源或展示选项变化时重建请求，避免父组件刷新时重复加载。 */
  @State private request: ImageKnifeOption | undefined = undefined;

  aboutToAppear(): void {
    this.updateRequest();
  }

  private updateRequest(): void {
    const image = resolveImageSource(this.source);
    if (!image) {
      this.request = undefined;
      return;
    }
    this.request = {
      loadSrc: image.loadSrc, signature: image.signature,
      placeholderSrc: this.placeholder, errorSrc: this.placeholder,
      placeholderObjectFit: ImageFit.Contain, errorObjectFit: ImageFit.Contain,
      objectFit: this.contentFit,
      downSampling: this.contentFit === ImageFit.Cover ?
        DownSamplingStrategy.AT_LEAST : DownSamplingStrategy.FIT_CENTER_QUALITY,
      writeCacheStrategy: image.loadSrc.startsWith('file:') ? CacheStrategy.MEMORY : CacheStrategy.DEFAULT
    };
  }

  build() {
    Stack() {
      if (this.request) {
        ImageKnifeComponent({ imageKnifeOption: this.request })
          .width('100%').height('100%')
      } else if (this.placeholder) {
        Image(this.placeholder).objectFit(ImageFit.Contain).width('100%').height('100%')
      }
    }.width('100%').height('100%')
    .accessibilityGroup(true).accessibilityText(this.contentDescription)
    .accessibilityLevel(this.contentDescription ? 'yes' : 'no-hide-descendants')
  }
}

@Preview({ title: '图片占位', colorMode: 'light' })
@Component
struct AppImageLightPreview {
  build() {
    Row({ space: 12 }) {
      AppImage({ placeholder: $r('app.media.timeline_empty') }).width(48).height(48)
      AppImage().width(64).height(48).backgroundColor($r('app.color.avatar'))
    }.padding(16).backgroundColor($r('app.color.background'))
  }
}

@Preview({ title: '无效图片回退', colorMode: 'dark' })
@Component
struct AppImageDarkPreview {
  build() {
    Row() {
      AppImage({ source: 'invalid://preview', placeholder: $r('app.media.timeline_empty') })
        .width(64).height(48)
    }.padding(16).backgroundColor($r('app.color.background'))
  }
}

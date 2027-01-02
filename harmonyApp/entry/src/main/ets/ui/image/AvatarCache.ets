import type { UIContext } from '@kit.ArkUI';
import { util } from '@kit.ArkTS';
import { fileIo as fs } from '@kit.CoreFileKit';
import { image } from '@kit.ImageKit';
import { photoAccessHelper } from '@kit.MediaLibraryKit';

const MAX_EDGE = 512;

/** 注册和个人信息各持有一个选图器。系统相册取消时不更改原头像。 */
@ObservedV2
export class AvatarPicker {
  /** 相册或异步缩略图处理期间，避免重复选择和提前提交注册。 */
  @Trace picking: boolean = false;
  /** 选图或解码失败时允许重试，上传结果由共享层单独反馈。 */
  @Trace failed: boolean = false;
  private cancelled: boolean = false;

  /** 页面销毁时标记失效，跳过尚未开始的解码写盘；已生成但未移交的临时文件仍会清理。 */
  cancel(): void {
    this.cancelled = true;
  }

  /** 只移交新的私有缩略图，取消后跳过回调，接收方返回 false 时也会清理文件。 */
  async pick(context: UIContext, accept: (path: string) => boolean): Promise<void> {
    if (this.cancelled || this.picking) {
      return;
    }
    this.picking = true;
    this.failed = false;
    try {
      const cacheDir = context.getHostContext()?.cacheDir;
      if (!cacheDir) {
        throw new Error('无法取得缓存目录');
      }
      const options = new photoAccessHelper.PhotoSelectOptions();
      options.MIMEType = photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE;
      options.maxSelectNumber = 1;
      const selection = await new photoAccessHelper.PhotoViewPicker().select(options);
      if (this.cancelled || !selection.photoUris.length) {
        return;
      }
      const directory = cacheDir + '/avatars';
      // 已存在的目录再次 mkdir 会报错，后续更换沿用同一个目录。
      if (!await fs.access(directory)) {
        await fs.mkdir(directory);
      }
      const path = directory + '/avatar_' + util.generateRandomUUID(true) + '.jpg';
      let accepted = false;
      try {
        await cacheAvatarThumbnail(selection.photoUris[0], path);
        if (!this.cancelled) {
          accepted = accept(path);
        }
      } finally {
        if (!accepted) {
          await fs.unlink(path).catch(() => {});
        }
      }
    } catch {
      if (!this.cancelled) {
        this.failed = true;
      }
    } finally {
      this.picking = false;
    }
  }
}

// 按原比例解码，不在 ArkTS 和 Kotlin 之间传递相册原图或像素数组。
async function cacheAvatarThumbnail(uri: string, path: string): Promise<void> {
  const input = await fs.open(uri, fs.OpenMode.READ_ONLY);
  let source: image.ImageSource | undefined;
  let pixels: image.PixelMap | undefined;
  try {
    source = image.createImageSource(input.fd);
    const size = (await source.getImageInfo()).size;
    const scale = Math.min(1, MAX_EDGE / Math.max(size.width, size.height));
    const orientation = await source.getImageProperty(image.PropertyKey.ORIENTATION).catch(() => '');
    pixels = await source.createPixelMap({
      editable: true,
      desiredSize: {
        width: Math.max(1, Math.round(size.width * scale)),
        height: Math.max(1, Math.round(size.height * scale))
      }
    });
    await applyOrientation(pixels, orientation);
    await writeThumbnail(pixels, path);
  } finally {
    await pixels?.release().catch(() => {});
    await source?.release().catch(() => {});
    await fs.close(input);
  }
}

// JPEG 重新编码时不保留原图元数据，先在缩略图上还原 EXIF 方向。
async function applyOrientation(pixels: image.PixelMap, orientation: string): Promise<void> {
  switch (orientation) {
    case 'Top-right':
      await pixels.flip(true, false);
      break;
    case 'Bottom-right':
      await pixels.rotate(180);
      break;
    case 'Bottom-left':
      await pixels.flip(false, true);
      break;
    case 'Left-top':
    case 'Right-bottom':
      await pixels.flip(true, false);
      await pixels.rotate(orientation === 'Left-top' ? 270 : 90);
      break;
    case 'Right-top':
      await pixels.rotate(90);
      break;
    case 'Left-bottom':
      await pixels.rotate(270);
      break;
  }
}

async function writeThumbnail(pixels: image.PixelMap, path: string): Promise<void> {
  const packer = image.createImagePacker();
  try {
    const output = await fs.open(path, fs.OpenMode.CREATE | fs.OpenMode.WRITE_ONLY);
    try {
      await packer.packToFile(pixels, output.fd, { format: 'image/jpeg', quality: 90 });
    } finally {
      await fs.close(output);
    }
  } finally {
    await packer.release();
  }
}

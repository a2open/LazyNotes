import { common } from '@kit.AbilityKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { CacheStrategy, ImageKnife } from '@ohos/imageknifepro';
import 'libimagecache.so';

const MAX_CACHE_COUNT = 256;
const MEMORY_CACHE_BYTES = 64 * 1024 * 1024;
const DISK_CACHE_BYTES = 50 * 1024 * 1024;

/** 进程共享图片缓存。磁盘只存可重新下载的图片，待同步的笔记图片另行持久化。 */
export class AppImageCache {
  private static initialization?: Promise<void>;

  /** 在主线程启动一次，多个窗口共用同一次初始化。失败时保留内存加载能力。 */
  static initialize(context: common.UIAbilityContext): Promise<void> {
    if (!AppImageCache.initialization) {
      const loader = ImageKnife.getInstance();
      loader.setCacheLimit(CacheStrategy.MEMORY, MAX_CACHE_COUNT, MEMORY_CACHE_BYTES);
      AppImageCache.initialization = loader.initFileCache(context, MAX_CACHE_COUNT, DISK_CACHE_BYTES)
        .catch(() => {
          hilog.warn(0, 'LazyNotes', '图片磁盘缓存初始化失败');
        });
    }
    return AppImageCache.initialization;
  }
}

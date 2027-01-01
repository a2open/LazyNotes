import { ConfigurationConstant, UIAbility } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import kn from 'libkn.so';
import { AppImageCache } from '../core/image/AppImageCache';

/** 加载页面前配置共享层持久目录、图片缓存和系统深浅色。 */
export default class EntryAbility extends UIAbility {
  onCreate(): void {
    kn.initialize(this.context.filesDir, this.context.cacheDir);
    AppImageCache.initialize(this.context);
    try {
      this.context.getApplicationContext()
        .setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET);
    } catch {
      hilog.warn(0, 'LazyNotes', '无法跟随系统主题');
    }
  }

  async onWindowStageCreate(stage: window.WindowStage): Promise<void> {
    try {
      await stage.loadContent('pages/Index');
    } catch {
      hilog.error(0, 'LazyNotes', '本地笔记页加载失败');
    }
  }
}

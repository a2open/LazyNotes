import { ConfigurationConstant, UIAbility } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { AppImageCache } from '../core/image/AppImageCache';

/** 初始化图片缓存，让时间线跟随系统深浅色。 */
export default class EntryAbility extends UIAbility {
  onCreate(): void {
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

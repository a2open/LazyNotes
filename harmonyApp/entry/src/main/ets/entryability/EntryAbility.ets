import { ConfigurationConstant, UIAbility } from '@kit.AbilityKit';
import { KeyboardAvoidMode, window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import kn from 'libkn.so';
import { AppImageCache } from '../core/image/AppImageCache';
import { NetworkSyncObserver } from '../core/network/NetworkSyncObserver';

/** 加载页面前配置共享层持久目录、图片缓存、网络恢复同步和系统深浅色。 */
export default class EntryAbility extends UIAbility {
  private readonly networkSync: NetworkSyncObserver = new NetworkSyncObserver();

  onCreate(): void {
    kn.initialize(this.context.filesDir, this.context.cacheDir);
    AppImageCache.initialize(this.context);
    if (kn.isAuthConfigured()) {
      this.networkSync.start(() => kn.requestSync());
    }
    try {
      this.context.getApplicationContext()
        .setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET);
    } catch {
      hilog.warn(0, 'LazyNotes', '无法跟随系统主题');
    }
  }

  /** 前台恢复时唤醒账号同步、离线核验与远端资料回读。 */
  onForeground(): void {
    kn.requestSync();
  }

  onDestroy(): void {
    this.networkSync.stop();
  }

  async onWindowStageCreate(stage: window.WindowStage): Promise<void> {
    try {
      await stage.loadContent('pages/Index');
    } catch {
      hilog.error(0, 'LazyNotes', '本地笔记页加载失败');
      return;
    }
    try {
      stage.getMainWindowSync().getUIContext().setKeyboardAvoidMode(KeyboardAvoidMode.RESIZE);
    } catch {
      hilog.warn(0, 'LazyNotes', '无法设置窗口键盘避让模式');
    }
  }
}

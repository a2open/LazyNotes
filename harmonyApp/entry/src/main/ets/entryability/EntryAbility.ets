import { ConfigurationConstant, UIAbility } from '@kit.AbilityKit';
import { KeyboardAvoidMode, window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import kn from 'libkn.so';
import { NetworkSyncObserver } from '../core/network/NetworkSyncObserver';
import { AppContainer, setAppContainer } from '../core/state/AppContainer';
import { AppImageCache } from '../ui/image/AppImageCache';

/** 加载页面前配置共享层持久目录、进程级依赖容器、图片缓存、网络恢复同步和系统深浅色。 */
export default class EntryAbility extends UIAbility {
  private readonly networkSync: NetworkSyncObserver = new NetworkSyncObserver();
  private container: AppContainer | null = null;

  onCreate(): void {
    kn.initialize(this.context.filesDir, this.context.cacheDir);
    AppImageCache.initialize(this.context);
    const accountStore = kn.createAccountStore();
    const container = new AppContainer(accountStore);
    this.container = container;
    setAppContainer(container);
    if (accountStore.isConfigured) {
      this.networkSync.start(() => this.container?.accountStore?.requestSync());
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
    this.container?.accountStore?.requestSync();
  }

  onDestroy(): void {
    this.networkSync.stop();
    this.container?.close();
    this.container = null;
    setAppContainer(null);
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

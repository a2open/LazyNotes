import { ConfigurationConstant, UIAbility } from '@kit.AbilityKit';
import { KeyboardAvoidMode, window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import kn from 'libkn.so';
import type { AccountStore } from '../../cpp/types/libkn/ffi_export';
import { NetworkSyncObserver } from '../core/network/NetworkSyncObserver';
import { AppContainer, setAppRootSession } from '../core/state/AppContainer';
import { AppImageCache } from '../ui/image/AppImageCache';

/** 加载页面前配置共享层持久目录、根级账号协调器与依赖容器、图片缓存、网络恢复同步和系统深浅色。 */
export default class EntryAbility extends UIAbility {
  private readonly networkSync: NetworkSyncObserver = new NetworkSyncObserver();
  private accountStore: AccountStore | null = null;

  onCreate(): void {
    kn.initialize(this.context.filesDir, this.context.cacheDir);
    AppImageCache.initialize(this.context);
    const accountStore = kn.createAccountStore();
    this.accountStore = accountStore;
    setAppRootSession({
      accountStore,
      container: new AppContainer(accountStore)
    });
    if (accountStore.isConfigured) {
      this.networkSync.start(() => this.accountStore?.requestSync());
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
    this.accountStore?.requestSync();
  }

  onDestroy(): void {
    this.networkSync.stop();
    this.accountStore?.close();
    this.accountStore = null;
    setAppRootSession(null);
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

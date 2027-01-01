import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

test('应用启动时先初始化共享目录，配置云环境时注册网络恢复监听并在前台与销毁时同步管理生命周期', async () => {
  const networkEvents = [];
  let onNetworkRecover;
  globalThis.__EntryNetworkStub = class NetworkSyncObserver {
    start(callback) {
      networkEvents.push('start');
      onNetworkRecover = callback;
    }
    stop() {
      networkEvents.push('stop');
      onNetworkRecover = undefined;
    }
  };
  // 运行真实 Ability 生命周期，替换系统模块、图片缓存和网络监听，避免加载设备动态库。
  const stubs = new Map([
    ['@kit.AbilityKit', 'export class UIAbility {} export const ConfigurationConstant = { ColorMode: {} }'],
    ['@kit.ArkUI', 'export const KeyboardAvoidMode = { OFFSET: 0, RESIZE: 1 }; export const window = {}'],
    ['@kit.PerformanceAnalysisKit', 'export const hilog = { warn() {}, error() {} }'],
    ['../core/image/AppImageCache', 'export const AppImageCache = { initialize() {} }'],
    ['../core/network/NetworkSyncObserver', 'export const NetworkSyncObserver = globalThis.__EntryNetworkStub']
  ]);
  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      const source = stubs.get(specifier);
      if (source) return { url: `data:text/javascript,${source}`, shortCircuit: true };
      return nextResolve(specifier, context);
    }
  });
  try {
    const { kn, default: EntryAbility } = await loadWithNativeStub('../entry/src/main/ets/entryability/EntryAbility');
    const calls = [];
    let configured = true;
    kn.initialize = (...dirs) => calls.push(['initialize', ...dirs]);
    kn.isAuthConfigured = () => configured;
    kn.requestSync = () => calls.push(['requestSync']);

    const ability = new EntryAbility();
    ability.context = { filesDir: '/sandbox', cacheDir: '/cache', getApplicationContext: () => ({ setColorMode() {} }) };
    ability.onCreate();
    await ability.onWindowStageCreate({
      loadContent: page => calls.push(['load', page]),
      getMainWindowSync: () => ({
        getUIContext: () => ({
          setKeyboardAvoidMode: mode => calls.push(['keyboardAvoidMode', mode])
        })
      })
    });
    assert.deepEqual(networkEvents, ['start']);
    assert.deepEqual(calls, [
      ['initialize', '/sandbox', '/cache'],
      ['load', 'pages/Index'],
      ['keyboardAvoidMode', 1]
    ]);

    onNetworkRecover();
    ability.onForeground();
    ability.onDestroy();
    assert.deepEqual(calls.slice(-2), [['requestSync'], ['requestSync']]);
    assert.deepEqual(networkEvents, ['start', 'stop']);

    // 未配置云环境时不注册网络恢复监听。
    configured = false;
    const guestAbility = new EntryAbility();
    guestAbility.context = ability.context;
    guestAbility.onCreate();
    assert.deepEqual(networkEvents, ['start', 'stop']);
  } finally {
    hook.deregister();
    delete globalThis.__EntryNetworkStub;
  }
});

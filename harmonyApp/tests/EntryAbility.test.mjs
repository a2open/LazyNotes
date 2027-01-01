import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

test('应用启动时在加载页面前把持久目录和缓存目录交给共享层', async () => {
  // 运行真实 Ability 生命周期，替换系统模块和图片缓存，避免加载设备动态库。
  const stubs = new Map([
    ['@kit.AbilityKit', 'export class UIAbility {} export const ConfigurationConstant = { ColorMode: {} }'],
    ['@kit.ArkUI', 'export const window = {}'],
    ['@kit.PerformanceAnalysisKit', 'export const hilog = {}'],
    ['../core/image/AppImageCache', 'export const AppImageCache = { initialize() {} }']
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
    kn.initialize = (...dirs) => calls.push(['initialize', ...dirs]);
    const ability = new EntryAbility();
    ability.context = { filesDir: '/sandbox', cacheDir: '/cache', getApplicationContext: () => ({ setColorMode() {} }) };
    ability.onCreate();
    await ability.onWindowStageCreate({ loadContent: page => calls.push(['load', page]) });
    assert.deepEqual(calls, [['initialize', '/sandbox', '/cache'], ['load', 'pages/Index']]);
  } finally {
    hook.deregister();
  }
});

import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import './arktsLoader.mjs';

const arkuiStub = [
  'export const KeyboardAvoidMode = { OFFSET: 0, RESIZE: 1, NONE: 4 };',
  'export const window = globalThis.__TestKeyboardWindow;'
].join('\n');
const hilogStub = 'export const hilog = { warn() {}, error() {} };';

globalThis.__TestKeyboardWindow = {
  findWindow() { throw new Error('no window'); },
  getLastWindow() { return Promise.reject(new Error('no window')); }
};
globalThis.Curve = { EaseOut: 1 };

const hook = registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === '@kit.ArkUI') {
      return { url: 'data:text/javascript,' + encodeURIComponent(arkuiStub), shortCircuit: true };
    }
    if (specifier === '@kit.PerformanceAnalysisKit') {
      return { url: 'data:text/javascript,' + encodeURIComponent(hilogStub), shortCircuit: true };
    }
    return nextResolve(specifier, context);
  },
  load(url, context, nextLoad) {
    const result = nextLoad(url, context);
    if (!url.endsWith('/KeyboardPadding.ets')) {
      return result;
    }
    // 保留 KeyboardAvoidLock 与 KeyboardHeightObserver 完整逻辑，忽略声明式组件与预览。
    const logicOnly = result.source.split('/**\n * 通用软键盘避让包装容器')[0];
    return { ...result, source: logicOnly };
  }
});

const { KeyboardAvoidLock, KeyboardHeightObserver } = await import('../entry/src/main/ets/ui/layout/KeyboardPadding')
  .finally(() => hook.deregister());

function createWindowStub() {
  const listeners = new Map();
  return {
    listeners,
    win: {
      on(event, fn) { listeners.set(event, fn); },
      off(event, fn) {
        if (listeners.get(event) === fn) {
          listeners.delete(event);
        }
      }
    }
  };
}

function createAvoidContext(initialMode = 1) {
  let mode = initialMode;
  const history = [];
  return {
    history,
    get mode() { return mode; },
    uiContext: {
      getKeyboardAvoidMode: () => mode,
      setKeyboardAvoidMode: next => {
        mode = next;
        history.push(next);
      }
    }
  };
}

test('KeyboardAvoidLock 锁定后恢复原模式，多个浮层交错开关按引用计数在最后释放时恢复', () => {
  const ctx = createAvoidContext(1);
  const first = new KeyboardAvoidLock();
  const second = new KeyboardAvoidLock();

  first.acquire(ctx.uiContext);
  // 同一锁重复 acquire 保持幂等。
  first.acquire(ctx.uiContext);
  assert.equal(ctx.mode, 4);
  assert.deepEqual(ctx.history, [4]);

  // 第二个浮层叠加进入时不会把原模式覆写为 NONE。
  second.acquire(ctx.uiContext);
  assert.equal(ctx.mode, 4);

  // 第一个浮层先释放时，第二个仍持有锁，保持 NONE。
  first.release();
  first.release();
  assert.equal(ctx.mode, 4);

  // 最后一个持有者释放时恢复最初的 RESIZE(1)。
  second.release();
  assert.equal(ctx.mode, 1);
  assert.deepEqual(ctx.history, [4, 4, 1]);
});

test('按窗口名绑定固定态软键盘监听，带动画换算 vp，支持联动锁定并在停止后复位', () => {
  const { listeners, win } = createWindowStub();
  let lookupCount = 0;
  globalThis.__TestKeyboardWindow.findWindow = name => {
    assert.equal(name, 'main-window');
    lookupCount++;
    return win;
  };

  const avoid = createAvoidContext(1);
  const animations = [];
  const uiContext = {
    ...avoid.uiContext,
    getWindowName: () => 'main-window',
    px2vp: px => px / 3,
    animateTo: (options, fn) => {
      animations.push(options);
      fn();
    }
  };

  const observer = new KeyboardHeightObserver();
  observer.start(uiContext, 180, true);
  // 重复调用保持幂等，不重复查找或注册监听。
  observer.start(uiContext, 180, true);
  assert.equal(lookupCount, 1);
  assert.equal(avoid.mode, 4);
  assert.equal(listeners.has('keyboardHeightChange'), true);

  // 键盘弹起 900px -> 300vp，通过 animateTo 更新。
  listeners.get('keyboardHeightChange')(900);
  assert.equal(observer.height, 300);
  assert.deepEqual(animations, [{ duration: 180, curve: Curve.EaseOut }]);

  // 相同高度不重复触发动画。
  listeners.get('keyboardHeightChange')(900);
  assert.equal(animations.length, 1);

  // 键盘收起归零。
  listeners.get('keyboardHeightChange')(0);
  assert.equal(observer.height, 0);
  assert.equal(animations.length, 2);

  observer.stop();
  assert.equal(listeners.size, 0);
  assert.equal(observer.height, 0);
  assert.equal(avoid.mode, 1, '停止监听后应恢复进入前的页面避让模式');
  // 重复 stop 安全无副作用。
  observer.stop();
});

test('windowName 为空时兜底 getLastWindow，不锁定模式时不改页面避让，stop 后丢弃延迟回调', async () => {
  const { listeners, win } = createWindowStub();
  let resolveWindow;
  globalThis.__TestKeyboardWindow.getLastWindow = () => new Promise(resolve => {
    resolveWindow = resolve;
  });

  const avoid = createAvoidContext(1);
  let animated = false;
  const uiContext = {
    ...avoid.uiContext,
    getWindowName: () => '',
    getHostContext: () => ({}),
    px2vp: px => px / 2,
    animateTo: () => { animated = true; }
  };

  // 启动后立刻停止，延迟返回的窗口不应注册监听。
  const canceled = new KeyboardHeightObserver();
  canceled.start(uiContext, 0);
  canceled.stop();
  resolveWindow(win);
  await Promise.resolve();
  assert.equal(listeners.size, 0);
  assert.deepEqual(avoid.history, []);

  // 正常异步获取窗口，duration=0 且 lockPageAvoid=false 时不改避让模式也不播放动画。
  const observer = new KeyboardHeightObserver();
  observer.start(uiContext, 0, false);
  resolveWindow(win);
  await Promise.resolve();
  assert.equal(listeners.has('keyboardHeightChange'), true);
  assert.deepEqual(avoid.history, []);

  listeners.get('keyboardHeightChange')(400);
  assert.equal(observer.height, 200);
  assert.equal(animated, false);

  observer.stop();
  assert.equal(listeners.size, 0);
  assert.equal(observer.height, 0);
  assert.deepEqual(avoid.history, []);
});

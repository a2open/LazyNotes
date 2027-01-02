import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { setImmediate } from 'node:timers/promises';
import './arktsLoader.mjs';

class DialogController {
  closeCalls = 0;
  close() {
    this.closeCalls++;
  }
}

async function loadHost() {
  globalThis.__HostTestDialogController = DialogController;
  const arkui = 'data:text/javascript,export const promptAction = { DialogController: globalThis.__HostTestDialogController }';
  const kits = 'data:text/javascript,export const hilog = { warn() {}, error() {} }';
  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      if (specifier === '@kit.ArkUI') return { url: arkui, shortCircuit: true };
      if (specifier === '@kit.PerformanceAnalysisKit') return { url: kits, shortCircuit: true };
      return nextResolve(specifier, context);
    },
    load(url, context, nextLoad) {
      const result = nextLoad(url, context);
      if (!url.endsWith('/AppDialogs.ets')) return result;
      const globals = 'const DialogAlignment = { Center: 0 }, Color = { Transparent: 0 }, BlurStyle = { NONE: 0 };\n';
      const hostOnly = result.source.split('@ComponentV2')[0];
      return { ...result, source: globals + hostOnly };
    }
  });
  try {
    return await import('../entry/src/main/ets/ui/component/AppDialogs.ets');
  } finally {
    hook.deregister();
    delete globalThis.__HostTestDialogController;
  }
}

const { AppDialogHost } = await loadHost();

function createFixture(openImpl = async () => 1) {
  const windows = [];
  let dismissals = 0;
  const prompt = {
    presentCustomDialog(builder, controller, options) {
      windows.push({ builder, controller, options });
      return openImpl();
    }
  };
  const context = { getPromptAction: () => prompt };
  const host = new AppDialogHost();
  return {
    windows,
    open(canDismiss, builder = () => {}) {
      host.open(context, builder, () => { dismissals++; }, canDismiss);
    },
    close() {
      host.close();
    },
    get dismissals() {
      return dismissals;
    }
  };
}

test('已打开时重复调用 open 复用同一窗口，按 canDismiss 动态控制遮罩与返回键是否触发关闭回调', () => {
  let allowDismiss = true;
  const host = createFixture();
  host.open(() => allowDismiss);
  host.open(() => allowDismiss);
  assert.equal(host.windows.length, 1);

  const [window] = host.windows;
  window.options.onWillDismiss({ dismiss: () => assert.fail('宿主不得绕过调用方直接关闭窗口') });
  assert.equal(host.dismissals, 1);
  assert.equal(window.controller.closeCalls, 0);

  // 业务处理中动态锁定关闭，遮罩与系统返回不再触发 onDismiss。
  allowDismiss = false;
  window.options.onWillDismiss({ dismiss: () => assert.fail('禁止关闭期间不得关闭窗口') });
  assert.equal(host.dismissals, 1);

  host.close();
  host.close();
  assert.equal(window.controller.closeCalls, 1);

  // 默认不传 canDismiss 时允许关闭。
  host.open();
  assert.equal(host.windows.length, 2);
  host.windows[1].options.onWillDismiss({});
  assert.equal(host.dismissals, 2);
  host.close();
});

test('打开失败时清空控制器并通知调用方回退，后续可重新打开', async () => {
  const host = createFixture(async () => {
    if (host.windows.length === 1) {
      throw new Error('无法打开');
    }
    return 2;
  });
  host.open();
  await setImmediate();
  assert.equal(host.dismissals, 1);

  host.open();
  assert.equal(host.windows.length, 2);
  host.close();
  assert.equal(host.windows[1].controller.closeCalls, 1);
});

test('旧弹窗异步失败迟到时，不清空新弹窗控制器且不触发旧关闭回调', async () => {
  let rejectFirst;
  const host = createFixture(() => {
    if (host.windows.length === 1) {
      return new Promise((_, reject) => {
        rejectFirst = reject;
      });
    }
    return Promise.resolve(2);
  });

  // 打开 A，立即关闭并打开 B，随后 A 的异步请求迟到失败。
  host.open();
  host.close();
  host.open();
  assert.equal(host.windows.length, 2);

  rejectFirst(new Error('旧弹窗打开失败'));
  await setImmediate();
  assert.equal(host.dismissals, 0);

  // 旧窗口迟到的 onWillDismiss 同样不得干扰新窗口。
  host.windows[0].options.onWillDismiss({});
  assert.equal(host.dismissals, 0);

  // 新弹窗 B 仍由宿主正常管理，可正常关闭。
  host.close();
  assert.equal(host.windows[1].controller.closeCalls, 1);
});

test('同步抛出异常时与异步失败统一清理控制器，并允许后续重新打开', () => {
  let shouldThrow = true;
  const host = createFixture(() => {
    if (shouldThrow) {
      throw new Error('上下文已失效');
    }
    return Promise.resolve(1);
  });

  host.open();
  assert.equal(host.dismissals, 1);

  shouldThrow = false;
  host.open();
  assert.equal(host.windows.length, 2);
  host.close();
  assert.equal(host.windows[1].controller.closeCalls, 1);
});

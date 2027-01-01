import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import './arktsLoader.mjs';

class DialogController {
  closeCalls = 0;
  close() {
    this.closeCalls++;
  }
}

async function loadGuestMergeModules() {
  globalThis.__MergeTestDialogController = DialogController;
  const arkui = 'data:text/javascript,export const promptAction = { DialogController: globalThis.__MergeTestDialogController }';
  const kits = 'data:text/javascript,export const hilog = { warn() {}, error() {} }';

  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      if (specifier === '@kit.ArkUI') return { url: arkui, shortCircuit: true };
      if (specifier === '@kit.PerformanceAnalysisKit') return { url: kits, shortCircuit: true };
      return nextResolve(specifier, context);
    },
    load(url, context, nextLoad) {
      const result = nextLoad(url, context);
      if (url.endsWith('/AppDialogs.ets')) {
        const globals = [
          'const DialogAlignment = { Center: 0 };',
          'const Color = { Transparent: 0 };',
          'const BlurStyle = { NONE: 0 };'
        ].join('\n') + '\n';
        const hostOnly = result.source.split('@ComponentV2')[0];
        return { ...result, source: globals + hostOnly };
      }
      if (url.endsWith('/GuestMergeDialog.ets')) {
        const hostBody = result.source.match(/export struct GuestMergeDialog \{([\s\S]*?)^  build\(\)/m)[1]
          .replace(/@(?:Param|Event|Builder)\s+/g, '')
          .replace(/@Monitor\([^)]+\)\s*/g, '');
        const cardBody = result.source.match(/export struct GuestMergeDialogCard \{([\s\S]*?)^  build\(\)/m)[1]
          .replace(/@Require\s+@Param\s+(\w+):\s*[^;]+;/g, '$1;')
          .replace(/@(?:Param|Event)\s+/g, '');
        const source = [
          `import { AppDialogHost } from '../../../ui/component/AppDialogs';`,
          `export let renderedCard = null;`,
          `export class GuestMergeDialogCard { constructor(props = {}) { Object.assign(this, props); } ${cardBody} }`,
          `const renderCard = props => { renderedCard = props; };`,
          `export class GuestMergeDialog { ${hostBody.replace('GuestMergeDialogCard(', 'renderCard(')} }`
        ].join('\n');
        return { format: 'module-typescript', source, shortCircuit: true };
      }
      return result;
    }
  });

  try {
    return await import('../entry/src/main/ets/feature/auth/components/GuestMergeDialog');
  } finally {
    hook.deregister();
    delete globalThis.__MergeTestDialogController;
  }
}

const mergeModule = await loadGuestMergeModules();
const { GuestMergeDialog, GuestMergeDialogCard } = mergeModule;

function mountMergeDialog() {
  const windows = [];
  const calls = [];
  const host = new GuestMergeDialog();
  host.onDismiss = () => calls.push('dismiss');
  host.onConfirm = () => calls.push('confirm');
  host.getUIContext = () => ({
    getPromptAction: () => ({
      presentCustomDialog(builder, controller, options) {
        windows.push({ builder, controller, options });
        return Promise.resolve(1);
      }
    })
  });

  function update(dialog) {
    host.dialog = dialog;
    host.syncDialog();
  }

  function renderCurrentCard(index = windows.length - 1) {
    windows[index].builder();
    return mergeModule.renderedCard;
  }

  return {
    windows,
    calls,
    update,
    renderCurrentCard,
    destroy() { host.aboutToDisappear(); }
  };
}

test('游客合并弹窗复用单窗口，合并中拦截关闭，失败后原位切回可重试，关闭或销毁释放窗口', () => {
  const { windows, calls, update, renderCurrentCard, destroy } = mountMergeDialog();
  update(null);
  assert.equal(windows.length, 0);

  const confirm = {
    email: 'xiaoman@example.com',
    noteCount: 20,
    merging: false,
    failed: false,
    needsCorrection: false,
    canConfirm: true,
    canDismiss: true
  };
  update(confirm);
  assert.equal(windows.length, 1);
  assert.equal(renderCurrentCard().dialog, confirm);

  // 确认态按返回键或遮罩仅上报取消回调，由共享层清空快照后关闭。
  windows[0].options.onWillDismiss({ dismiss: () => assert.fail('不能绕过共享层直接关闭弹窗') });
  assert.deepEqual(calls, ['dismiss']);
  assert.equal(windows[0].controller.closeCalls, 0);

  // 合并期间动态拦截关闭，不重复打开新窗口。
  const merging = { ...confirm, merging: true, canConfirm: false, canDismiss: false };
  update(merging);
  assert.equal(windows.length, 1);
  assert.equal(renderCurrentCard().dialog, merging);
  windows[0].options.onWillDismiss({ dismiss: () => assert.fail('合并期间不得关闭') });
  assert.deepEqual(calls, ['dismiss']);

  // 合并失败后原位恢复关闭与重试。
  const failed = { ...confirm, failed: true, canConfirm: true, canDismiss: true };
  update(failed);
  assert.equal(windows.length, 1);
  renderCurrentCard().onConfirm();
  assert.deepEqual(calls, ['dismiss', 'confirm']);

  // 共享层清空状态后关闭原生窗口。
  update(null);
  assert.equal(windows[0].controller.closeCalls, 1);

  // 重新打开后宿主销毁也应关闭窗口。
  update(confirm);
  assert.equal(windows.length, 2);
  destroy();
  assert.equal(windows[1].controller.closeCalls, 1);
});

test('游客合并卡片根据状态准确映射按钮文案、目标邮箱数量和错误说明', () => {
  const base = {
    email: 'xiaoman@example.com',
    noteCount: 20,
    merging: false,
    failed: false,
    needsCorrection: false,
    canConfirm: true,
    canDismiss: true
  };
  const normal = new GuestMergeDialogCard({ dialog: base });
  assert.equal(normal.confirmText, '合并');
  assert.equal(
    normal.messageText,
    '将本机的 20 条游客笔记合并到 xiaoman@example.com？选择「暂不合并」后数据仍保留在本机游客空间，退出账号后可继续查看。'
  );
  assert.equal(normal.errorText, '');

  const merging = new GuestMergeDialogCard({
    dialog: { ...base, merging: true, canConfirm: false, canDismiss: false }
  });
  assert.equal(merging.confirmText, '合并中…');
  assert.equal(merging.errorText, '');

  const failed = new GuestMergeDialogCard({
    dialog: { ...base, failed: true }
  });
  assert.equal(failed.confirmText, '重试合并');
  assert.equal(failed.errorText, '合并写入失败，请重试。游客笔记仍保留在本机。');

  const needsCorrection = new GuestMergeDialogCard({
    dialog: { ...base, failed: true, needsCorrection: true, canConfirm: false }
  });
  assert.equal(needsCorrection.confirmText, '合并');
  assert.equal(
    needsCorrection.errorText,
    '游客笔记已保留。请选择「暂不合并」，退出账号检查正文和标签，修正后重新登录。'
  );
});

import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { setImmediate } from 'node:timers/promises';
import './arktsLoader.mjs';

let closeBehavior = () => {};

class DialogController {
  closeCalls = 0;
  close() {
    this.closeCalls++;
    closeBehavior(this);
  }
}

async function loadTagDialogModules() {
  const arkui = 'data:text/javascript,export const promptAction = { DialogController: globalThis.__TestDialogController }';
  const kits = 'data:text/javascript,export const hilog = { warn() {}, error() {} }';
  globalThis.__TestDialogController = DialogController;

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
      if (url.endsWith('/TagManagementDialogs.ets')) {
        // 提取两个公开弹窗卡片的计算属性逻辑，独立验证各卡片错误文案边界。
        const renameError = result.source.match(/export struct TagRenameDialogCard \{[\s\S]*?(get errorText\(\): string \{[\s\S]*?^  \})/m)[1];
        const deleteError = result.source.match(/export struct TagDeleteDialogCard \{[\s\S]*?(get errorText\(\): string \{[\s\S]*?^  \})/m)[1];
        const source = [
          `import { TagError } from '../../../core/generated/SharedEnums';`,
          `export class TagRenameDialogCard { error = null; constructor(props = {}) { Object.assign(this, props); } ${renameError} }`,
          `export class TagDeleteDialogCard { tag = { id: '', name: '', count: 0 }; error = null; constructor(props = {}) { Object.assign(this, props); } ${deleteError} }`
        ].join('\n');
        return { format: 'module-typescript', source, shortCircuit: true };
      }
      if (url.endsWith('/TagManagementScreen.ets')) {
        // 保留 Screen 的状态属性、@Monitor 方法、销毁钩子及弹窗分支分发逻辑。
        const body = result.source.match(/export struct TagManagementScreen \{([\s\S]*?)^  @LocalBuilder/m)[1]
          .replace(/@Require\s+@Param\s+(\w+):\s*[^;]+;/g, '$1;')
          .replace(/@Param\s+/g, '')
          .replace(/@Monitor\([^)]+\)\s*/g, '')
          .replace(/@Builder\s*/g, '');
        const source = [
          `import { hilog } from '@kit.PerformanceAnalysisKit';`,
          `import { TagDialogKind, TagError, ViewState } from '../../core/generated/SharedEnums';`,
          `import { AppDialogHost } from '../../ui/component/AppDialogs';`,
          `import { TagManagementActions } from './TagManagementActions';`,
          `export let renderedCard = null;`,
          `const TagRenameDialogCard = props => { renderedCard = { type: 'Rename', props }; };`,
          `const TagDeleteDialogCard = props => { renderedCard = { type: 'Delete', props }; };`,
          `export class TagManagementScreen { ${body} }`
        ].join('\n');
        return { format: 'module-typescript', source, shortCircuit: true };
      }
      return result;
    }
  });

  try {
    const enums = await import('../entry/src/main/ets/core/generated/SharedEnums');
    const dialogs = await import('../entry/src/main/ets/feature/tags/components/TagManagementDialogs');
    const screenModule = await import('../entry/src/main/ets/feature/tags/TagManagementScreen');
    return { ...enums, ...dialogs, ...screenModule };
  } finally {
    hook.deregister();
    delete globalThis.__TestDialogController;
  }
}

const {
  TagDialogKind,
  TagError,
  TagRenameDialogCard,
  TagDeleteDialogCard,
  TagManagementScreen,
  renderedCard: _unused,
  ...screenExports
} = await loadTagDialogModules();
const screenModule = await import('../entry/src/main/ets/feature/tags/TagManagementScreen').catch(() => screenExports);

function mountScreen(openImpl = () => Promise.resolve(1)) {
  closeBehavior = () => {};
  const windows = [];
  const toasts = [];
  const actions = [];
  const screen = new TagManagementScreen();
  screen.actions = {
    onBack: () => actions.push('back'),
    onRetryRead: () => actions.push('retry'),
    onRequestRename: id => actions.push(['requestRename', id]),
    onUpdateRenameInput: name => actions.push(name),
    onRequestDelete: id => actions.push(['requestDelete', id]),
    onDismissDialog: () => actions.push('dismiss'),
    onConfirmRename: () => actions.push('rename'),
    onConfirmDelete: () => actions.push('delete')
  };
  const prompt = {
    presentCustomDialog(builder, controller, options) {
      windows.push({ builder, controller, options });
      return openImpl();
    },
    showToast({ message }) {
      toasts.push(message);
    }
  };
  screen.getUIContext = () => ({ getPromptAction: () => prompt });

  function update(patch) {
    const { dialogKind, deleteTarget, error } = screen;
    Object.assign(screen, patch);
    if (screen.error !== error) {
      screen.onErrorChange();
    }
    if (screen.dialogKind !== dialogKind || screen.deleteTarget !== deleteTarget) {
      screen.syncDialog();
    }
  }

  function renderCurrentDialog(windowIndex = windows.length - 1) {
    windows[windowIndex].builder();
    return screenModule.renderedCard;
  }

  return {
    screen,
    windows,
    toasts,
    actions,
    update,
    renderCurrentDialog,
    destroy() { screen.aboutToDisappear(); }
  };
}

test('原生弹窗拦截遮罩与返回键，写入期间等待共享层允许关闭，标签缺失在页面提示 Toast', async () => {
  const { windows, toasts, actions, update, destroy } = mountScreen();
  update({ dialogKind: null });
  assert.equal(windows.length, 0);

  // 打开重命名弹窗，点击遮罩/系统返回只通知共享层，不绕过共享层直接关闭。
  update({ dialogKind: TagDialogKind.Rename, renameInput: '工作', canConfirm: true });
  assert.equal(windows.length, 1);
  const first = windows[0];
  first.options.onWillDismiss({ dismiss: () => assert.fail('不能绕过共享层直接关闭窗口') });
  assert.deepEqual(actions, ['dismiss']);
  assert.equal(first.controller.closeCalls, 0);

  // 共享层清空弹窗快照后关闭原生窗口。
  update({ dialogKind: null, renameInput: '', canConfirm: false });
  assert.equal(first.controller.closeCalls, 1);

  // 删除弹窗在写入期间由通用宿主直接拦截遮罩与返回键，窗口保持存活。
  const tag = { id: 'a', name: '工作', count: 1 };
  update({ dialogKind: TagDialogKind.Delete, deleteTarget: tag, canConfirm: true });
  assert.equal(windows.length, 2);
  const second = windows[1];
  update({ writing: true, canConfirm: false });
  second.options.onWillDismiss({ dismiss: () => assert.fail('写入期间不能直接关闭') });
  await setImmediate();
  assert.deepEqual(actions, ['dismiss']);
  assert.equal(second.controller.closeCalls, 0);

  // 提交时发现标签已被移除：弹窗关闭并在列表页提示 Toast。
  update({ writing: false, dialogKind: null, deleteTarget: null, error: TagError.MissingTag });
  assert.equal(second.controller.closeCalls, 1);
  assert.deepEqual(toasts, ['标签已不存在']);

  destroy();
});

test('删除弹窗等待目标标签就绪，目标清空时关闭', () => {
  const { windows, update, destroy } = mountScreen();
  update({ dialogKind: TagDialogKind.Delete });
  assert.equal(windows.length, 0);
  update({ deleteTarget: { id: 'a', name: '工作', count: 1 } });
  assert.equal(windows.length, 1);
  update({ deleteTarget: null });
  assert.equal(windows[0].controller.closeCalls, 1);
  destroy();
});

test('重命名草稿、冲突、读取重试与删除数量变化均复用同一窗口原位刷新卡片', async () => {
  const { windows, actions, update, renderCurrentDialog, destroy } = mountScreen();
  update({ dialogKind: TagDialogKind.Rename, renameInput: '工作', canConfirm: true });
  assert.equal(windows.length, 1);

  let card = renderCurrentDialog();
  assert.equal(card.type, 'Rename');
  card.props.onUpdateRenameInput('灵感');
  update({ renameInput: '灵感' });

  card = renderCurrentDialog();
  assert.equal(card.props.renameInput, '灵感');
  card.props.onConfirm();
  update({ error: TagError.NameConflict });
  assert.equal(renderCurrentDialog().props.error, TagError.NameConflict);

  update({ readFailed: true, canConfirm: false });
  card = renderCurrentDialog();
  assert.equal(card.props.readFailed, true);
  assert.equal(card.props.canConfirm, false);
  card.props.onRetryRead();
  update({ loading: true });
  assert.equal(renderCurrentDialog().props.loading, true);
  assert.equal(windows.length, 1, '状态变化不应重复打开新弹窗');

  card.props.onDismiss();
  update({ dialogKind: null, readFailed: false, loading: false, error: null });
  assert.equal(windows[0].controller.closeCalls, 1);

  // 打开删除弹窗，关联数量变化后仍在同一窗口展示最新计数等待再次确认。
  const tag = { id: 'a', name: '项目', count: 1 };
  update({ dialogKind: TagDialogKind.Delete, deleteTarget: tag, canConfirm: true });
  assert.equal(windows.length, 2);
  card = renderCurrentDialog();
  assert.equal(card.type, 'Delete');
  card.props.onConfirm();

  update({ deleteTarget: { ...tag, count: 3 }, error: TagError.CountChanged });
  card = renderCurrentDialog();
  assert.equal(windows.length, 2);
  assert.equal(card.props.tag.count, 3);
  assert.equal(card.props.error, TagError.CountChanged);
  assert.deepEqual(actions, ['灵感', 'rename', 'retry', 'dismiss', 'delete']);

  destroy();
  assert.equal(windows[1].controller.closeCalls, 1);
});

test('重命名卡片与删除卡片各自只映射自身职责范围内的错误文案', () => {
  assert.equal(new TagRenameDialogCard({ error: null }).errorText, '');
  assert.equal(
    new TagRenameDialogCard({ error: TagError.NameConflict }).errorText,
    '已存在同名标签，请换一个名称'
  );
  assert.equal(
    new TagRenameDialogCard({ error: TagError.InvalidName }).errorText,
    '标签不能为空，也不能含空白、不可见字符或「#，。！？、,!?」'
  );
  assert.equal(
    new TagRenameDialogCard({ error: TagError.WriteFailed }).errorText,
    '保存失败，请重试'
  );
  assert.equal(new TagRenameDialogCard({ error: TagError.CountChanged }).errorText, '');

  const tag = { id: 'a', name: '项目', count: 5 };
  assert.equal(new TagDeleteDialogCard({ tag, error: null }).errorText, '');
  assert.equal(
    new TagDeleteDialogCard({ tag, error: TagError.CountChanged }).errorText,
    '关联笔记数已更新为 5 条，请再次确认删除。'
  );
  assert.equal(
    new TagDeleteDialogCard({ tag, error: TagError.WriteFailed }).errorText,
    '删除失败，请重试'
  );
  assert.equal(new TagDeleteDialogCard({ tag, error: TagError.NameConflict }).errorText, '');
});

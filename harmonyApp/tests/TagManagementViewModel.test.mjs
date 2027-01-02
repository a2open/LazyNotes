import assert from 'node:assert/strict';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

const { kn, TagManagementViewModel } =
  await loadWithNativeStub('../entry/src/main/ets/feature/tags/TagManagementViewModel');

function createFixture(actions = {}) {
  let receive;
  let retryCount = 0;
  const store = {
    snapshot: {
      viewState: { name: 'Loading' },
      tags: [],
      dialog: null,
      error: null,
      loading: true,
      readFailed: false,
      writing: false,
      canConfirm: false,
      showReadErrorBanner: false
    },
    ...actions,
    retryRead() { retryCount++; },
    close() {}
  };
  kn.createTagManagementStore = () => store;
  kn.observeTagManagement = (session, observer) => {
    assert.equal(session, store);
    receive = observer;
    return { cancel() { receive = undefined; } };
  };
  const model = new TagManagementViewModel();
  return {
    model,
    publish(state) { receive('sharesTagsWith' in state ? state : { sharesTagsWith: () => false, ...state }); },
    retries() { return retryCount; }
  };
}

test('首帧前显示加载，首次失败在原会话重试，空态和读取失败分开显示', () => {
  const { model, publish, retries } = createFixture();
  model.startObserving();
  assert.equal(model.viewState, 'Loading');
  const failure = { viewState: { name: 'Failure' }, tags: [], showReadErrorBanner: false };
  publish(failure);
  assert.equal(model.viewState, 'Failure');
  model.retryRead();
  assert.equal(retries(), 1);
  publish({ ...failure, viewState: { name: 'Loading' }, sharesTagsWith: () => true });
  assert.equal(model.viewState, 'Loading');
  publish({ viewState: { name: 'Empty' }, tags: [], sharesTagsWith: () => false });
  assert.equal(model.viewState, 'Empty');
  model.close();
  assert.equal(retries(), 1);
  assert.deepEqual(model.tags, []);
});

test('订阅中断与重试不重读跨语言数组，同一标签计数变化和最后一项消失时替换列表', () => {
  const { model, publish } = createFixture();
  model.startObserving();
  const tags = [{ id: 'a', name: '灵感', count: 1 }];
  const loaded = { viewState: { name: 'Success' }, tags, showReadErrorBanner: false, sharesTagsWith: () => false };
  publish(loaded);
  const failed = {
    viewState: loaded.viewState,
    showReadErrorBanner: true,
    sharesTagsWith: previous => previous === loaded,
    get tags() { assert.fail('列表未变化时不应读取数组'); }
  };
  publish(failed);
  assert.equal(model.state.showReadErrorBanner, true);
  assert.equal(model.tags, tags);
  model.retryRead();
  publish({
    viewState: loaded.viewState,
    loading: true,
    sharesTagsWith: previous => previous === failed,
    get tags() { assert.fail('重试期间应复用数组'); }
  });
  assert.equal(model.tags, tags);
  const updated = [{ ...tags[0], count: 2 }];
  publish({ ...loaded, tags: updated, sharesTagsWith: () => false });
  assert.equal(model.tags, updated);
  assert.equal(model.state.showReadErrorBanner, false);
  publish({ viewState: { name: 'Empty' }, tags: [], sharesTagsWith: () => false });
  assert.deepEqual(model.tags, []);
  model.close();
});

test('改名输入原样提交，冲突与取消只更新弹窗，不重新读取标签数组', () => {
  const calls = [];
  const { model, publish } = createFixture({
    requestRename(id) { calls.push(['rename', id]); },
    updateName(name) { calls.push(['input', name]); },
    confirmRename() { calls.push(['confirmRename']); },
    dismiss() { calls.push(['dismiss']); }
  });
  const tag = { id: 'a', name: '工作', count: 2 };
  const tags = [tag];
  model.startObserving();
  publish({ tags, dialog: null });
  assert.equal(model.dialogKind, null);
  model.requestRename(tag.id);
  const draft = ' 灵感 ';
  const dialog = { kind: { name: 'Rename' }, tag, renameInput: draft };
  const unchanged = (dialog = null, error = null) => ({
    dialog, error,
    sharesTagsWith: () => true,
    get tags() { assert.fail('弹窗变化不应重复读取数组'); }
  });
  model.updateRenameInput(draft);
  publish(unchanged(dialog));
  assert.equal(model.dialog, dialog);
  assert.equal(model.dialogKind, 'Rename');
  model.confirmRename();
  publish(unchanged(dialog, { name: 'NameConflict' }));
  assert.equal(model.error, 'NameConflict');
  assert.equal(model.dialog.renameInput, draft);
  assert.equal(model.tags, tags);
  model.dismissDialog();
  publish(unchanged());
  assert.equal(model.dialog, null);
  assert.equal(model.dialogKind, null);
  assert.equal(model.error, null);
  assert.deepEqual(calls, [['rename', 'a'], ['input', draft], ['confirmRename'], ['dismiss']]);
  model.close();
});

test('删除只使用弹窗确认的数量，数量变化后等待再次确认，出栈时清空列表', () => {
  const calls = [];
  const { model, publish } = createFixture({
    requestDelete(id) { calls.push(['delete', id]); },
    confirmDelete() { calls.push(['confirmDelete']); }
  });
  model.startObserving();
  const tag = { id: 'a', name: '项目', count: 2 };
  publish({ tags: [tag] });
  model.requestDelete(tag.id);
  const dialog = { kind: { name: 'Delete' }, tag };
  const changed = { ...tag, count: 3 };
  publish({ tags: [changed], dialog, sharesTagsWith: () => false });
  assert.equal(model.tags[0].count, 3);
  assert.equal(model.dialogKind, 'Delete');
  assert.equal(model.dialog.tag.count, 2);
  model.confirmDelete();
  publish({
    dialog: { ...dialog, tag: changed }, error: { name: 'CountChanged' }, sharesTagsWith: () => true
  });
  assert.equal(model.dialog.tag.count, 3);
  assert.equal(model.error, 'CountChanged');
  assert.equal(calls.length, 2);
  model.confirmDelete();
  publish({ tags: [], dialog: null, sharesTagsWith: () => false });
  assert.equal(model.dialog, null);
  assert.deepEqual(model.tags, []);
  model.close();
  assert.deepEqual(calls, [['delete', 'a'], ['confirmDelete'], ['confirmDelete']]);
});

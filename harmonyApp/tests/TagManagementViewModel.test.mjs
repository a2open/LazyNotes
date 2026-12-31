import assert from 'node:assert/strict';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

const { kn, TagManagementViewModel } =
  await loadWithNativeStub('../entry/src/main/ets/feature/tags/TagManagementViewModel');

function createFixture() {
  const model = new TagManagementViewModel();
  let receive;
  let retryCount = 0;
  const store = {
    retryRead() { retryCount++; },
    close() {}
  };
  kn.createTagManagementStore = () => store;
  kn.observeTagManagement = (session, observer) => {
    assert.equal(session, store);
    receive = observer;
    return { cancel() { receive = undefined; } };
  };
  return {
    model,
    publish(state) { receive(state); },
    retries() { return retryCount; }
  };
}

test('首帧前显示加载，首次失败在原会话重试，空态和读取失败分开显示', () => {
  const { model, publish, retries } = createFixture();
  model.open();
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
  model.retryRead();
  assert.equal(retries(), 1);
  assert.equal(model.state, null);
});

test('订阅中断与重试不重读跨语言数组，同一标签计数变化和最后一项消失时替换列表', () => {
  const { model, publish } = createFixture();
  model.open();
  const tags = [{ id: 'a', name: '灵感', count: 1 }];
  const loaded = { viewState: { name: 'Success' }, tags, showReadErrorBanner: false };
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

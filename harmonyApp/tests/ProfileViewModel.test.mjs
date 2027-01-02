import assert from 'node:assert/strict';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

const { kn, ProfileViewModel } = await loadWithNativeStub('../entry/src/main/ets/feature/profile/ProfileViewModel');
const { AppContainer } = await loadWithNativeStub('../entry/src/main/ets/core/state/AppContainer');

function createFixture() {
  const calls = [];
  const observers = new Set();
  let current = { noteCount: 0, tagCount: 0, loading: true, readFailed: false };
  let identity = { signedIn: false };
  const store = {
    get snapshot() { return { stats: current, identity }; },
    retryStats() { calls.push('retry'); },
    close() { calls.push('close'); }
  };
  kn.createProfileStore = (account, ...args) => {
    assert.equal(account, null);
    calls.push(['create', ...args]);
    return store;
  };
  kn.observeProfile = (session, receive) => {
    assert.equal(session, store);
    calls.push('observe');
    observers.add(receive);
    receive({ stats: current, identity });
    return {
      cancel() {
        calls.push('cancel');
        observers.delete(receive);
      }
    };
  };
  return {
    model: new ProfileViewModel(),
    calls,
    observers,
    publish(stats, nextIdentity = identity) {
      identity = nextIdentity;
      current = stats;
      observers.forEach(receive => receive({ stats, identity }));
    }
  };
}

test('游客主页反复显示只订阅一次，隐藏期间不刷新，恢复时立即接收最新统计，出栈释放', () => {
  const { model, calls, observers, publish } = createFixture();
  assert.equal(model.state.stats.loading, true);
  model.startObserving();
  model.startObserving();
  assert.equal(model.state.stats.loading, true);
  assert.equal(observers.size, 1);
  const empty = { noteCount: 0, tagCount: 0, loading: false, readFailed: false };
  publish(empty);
  model.stopObserving();
  model.stopObserving();
  assert.equal(observers.size, 0);
  const saved = { ...empty, noteCount: 3, tagCount: 2 };
  publish(saved);
  assert.equal(model.state.stats, empty);
  model.startObserving();
  assert.equal(model.state.stats, saved);
  model.close();
  assert.equal(observers.size, 0);
  assert.deepEqual(calls, [['create', true, true], 'observe', 'cancel', 'observe', 'cancel', 'close']);
});

test('统计读取失败在原会话中重试，出栈后释放会话', () => {
  const { model, calls, publish } = createFixture();
  model.startObserving();
  publish({ noteCount: 0, tagCount: 0, loading: false, readFailed: true });
  assert.equal(model.state?.stats.readFailed, true);
  model.retryStats();
  const recovered = { noteCount: 1, tagCount: 1, loading: false, readFailed: false };
  publish(recovered);
  assert.equal(model.state?.stats, recovered);
  model.close();
  assert.deepEqual(calls, [['create', true, true], 'observe', 'retry', 'cancel', 'close']);
});

test('恢复个人主页时同时取回身份和统计，关闭时释放会话', () => {
  const { model, publish } = createFixture();
  model.startObserving();
  assert.equal(model.state.identity.signedIn, false);
  model.stopObserving();
  const identity = { signedIn: true, subtitle: 'xiaoman@example.com' };
  const stats = { noteCount: 2, tagCount: 1, loading: false, readFailed: false };
  publish(stats, identity);
  assert.equal(model.state.identity.signedIn, false);
  model.startObserving();
  assert.equal(model.state.identity, identity);
  assert.equal(model.state.stats, stats);
  model.close();
});

test('系统选图期间页面已退订，按共享层最新权限决定是否接收缩略图', () => {
  const paths = [];
  const store = {
    snapshot: { canEditProfile: true, nicknameDraft: null },
    replaceAvatar(path) { paths.push(path); },
    close() {}
  };
  kn.createProfileStore = () => store;
  kn.observeProfile = (_, receive) => {
    receive(store.snapshot);
    return { cancel() {} };
  };
  const model = new ProfileViewModel(AppContainer.guest(), false);
  model.startObserving();
  model.stopObserving();
  store.snapshot = { canEditProfile: false };
  assert.equal(model.replaceAvatar('expired.jpg'), false);
  store.snapshot = { canEditProfile: true, nicknameDraft: '编辑中' };
  assert.equal(model.replaceAvatar('editing.jpg'), false);
  store.snapshot = { canEditProfile: true, nicknameDraft: null };
  assert.equal(model.replaceAvatar('accepted.jpg'), true);
  model.close();
  assert.deepEqual(paths, ['accepted.jpg']);
});

test('手动同步转发给共享层，关闭时释放会话', () => {
  let manualSyncs = 0;
  let closed = 0;
  const store = {
    snapshot: { identity: { signedIn: true }, stats: { noteCount: 1, tagCount: 0, loading: false, readFailed: false } },
    requestManualSync() { manualSyncs++; },
    close() { closed++; }
  };
  kn.createProfileStore = () => store;
  kn.observeProfile = (_, receive) => {
    receive({ identity: { signedIn: true }, stats: { noteCount: 1, tagCount: 0, loading: false, readFailed: false } });
    return { cancel() {} };
  };
  const model = new ProfileViewModel();
  model.startObserving();
  model.requestManualSync();
  model.close();
  assert.equal(manualSyncs, 1);
  assert.equal(closed, 1);
});

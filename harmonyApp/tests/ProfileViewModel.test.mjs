import assert from 'node:assert/strict';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

const { kn, ProfileViewModel } = await loadWithNativeStub('../entry/src/main/ets/feature/profile/ProfileViewModel');

function createFixture() {
  const calls = [];
  const observers = new Set();
  let current = { noteCount: 0, tagCount: 0, loading: true, readFailed: false };
  let identity = { signedIn: false };
  const store = {
    retryStats() { calls.push('retry'); },
    close() { calls.push('close'); }
  };
  kn.createProfileStore = (...args) => {
    calls.push(['create', ...args]);
    return store;
  };
  kn.observeProfile = (session, receive) => {
    assert.equal(session, store);
    calls.push('observe');
    observers.add(receive);
    receive(current, identity);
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
      observers.forEach(receive => receive(stats, identity));
    }
  };
}

test('游客主页反复显示只订阅一次，隐藏期间不刷新，恢复时立即接收最新统计，出栈释放', () => {
  const { model, calls, observers, publish } = createFixture();
  assert.equal(model.stats, null);
  model.open();
  model.open();
  assert.equal(model.stats.loading, true);
  assert.equal(observers.size, 1);
  const empty = { noteCount: 0, tagCount: 0, loading: false, readFailed: false };
  publish(empty);
  model.hide();
  model.hide();
  assert.equal(observers.size, 0);
  const saved = { ...empty, noteCount: 3, tagCount: 2 };
  publish(saved);
  assert.equal(model.stats, empty);
  model.open();
  assert.equal(model.stats, saved);
  model.close();
  model.close();
  assert.equal(observers.size, 0);
  assert.equal(model.stats, null);
  assert.deepEqual(calls, [['create'], 'observe', 'cancel', 'observe', 'cancel', 'close']);
});

test('统计读取失败在原会话中重试，退出后重试不再触发', () => {
  const { model, calls, publish } = createFixture();
  model.open();
  publish({ noteCount: 0, tagCount: 0, loading: false, readFailed: true });
  assert.equal(model.stats.readFailed, true);
  model.retryStats();
  const recovered = { noteCount: 1, tagCount: 1, loading: false, readFailed: false };
  publish(recovered);
  assert.equal(model.stats, recovered);
  model.close();
  model.retryStats();
  assert.deepEqual(calls, [['create'], 'observe', 'retry', 'cancel', 'close']);
});

test('恢复个人主页时同时取回身份和统计，关闭时释放身份', () => {
  const { model, publish } = createFixture();
  model.open();
  assert.equal(model.identity.signedIn, false);
  model.hide();
  const identity = { signedIn: true, subtitle: 'xiaoman@example.com' };
  const stats = { noteCount: 2, tagCount: 1, loading: false, readFailed: false };
  publish(stats, identity);
  assert.equal(model.identity.signedIn, false);
  model.open();
  assert.equal(model.identity, identity);
  assert.equal(model.stats, stats);
  model.close();
  assert.equal(model.identity, null);
});

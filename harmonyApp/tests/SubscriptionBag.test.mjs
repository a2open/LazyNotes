import assert from 'node:assert/strict';
import { test } from 'node:test';
import './arktsLoader.mjs';

const { SubscriptionBag } = await import('../entry/src/main/ets/core/viewmodel/SubscriptionBag');
const { BaseViewModel } = await import('../entry/src/main/ets/core/viewmodel/BaseViewModel');

test('空容器初始未激活，添加单个或多个订阅后按顺序统一取消并支持复用', () => {
  const bag = new SubscriptionBag();
  const canceled = [];
  assert.equal(bag.isActive, false);

  bag.add(
    { cancel() { canceled.push('identity'); } },
    { cancel() { canceled.push('timeline'); } }
  );
  assert.equal(bag.isActive, true);

  bag.cancelAll();
  assert.equal(bag.isActive, false);
  assert.deepEqual(canceled, ['identity', 'timeline']);

  // 重复取消保持幂等，不重复调用旧订阅的 cancel。
  bag.cancelAll();
  assert.deepEqual(canceled, ['identity', 'timeline']);

  // 取消后可继续复用同一容器。
  bag.add({ cancel() { canceled.push('reopened'); } });
  assert.equal(bag.isActive, true);
  bag.cancelAll();
  assert.equal(bag.isActive, false);
  assert.deepEqual(canceled, ['identity', 'timeline', 'reopened']);
});

test('cancelAll 先清空状态再逐个取消，重入或异常不残留旧句柄', () => {
  const bag = new SubscriptionBag();
  const calls = [];
  bag.add(
    {
      cancel() {
        calls.push(['first', bag.isActive]);
        bag.cancelAll();
      }
    },
    {
      cancel() {
        calls.push(['second', bag.isActive]);
      }
    }
  );
  bag.cancelAll();
  assert.deepEqual(calls, [['first', false], ['second', false]]);
  assert.equal(bag.isActive, false);

  let secondCanceled = false;
  bag.add(
    { cancel() { throw new Error('boom'); } },
    { cancel() { secondCanceled = true; } }
  );
  assert.throws(() => bag.cancelAll(), { message: 'boom' });
  assert.equal(bag.isActive, false);
  assert.equal(secondCanceled, false);
});

test('BaseViewModel 统一去重 startObserving、收集多条订阅并在 stopObserving 时全部取消', () => {
  const events = [];
  class SampleViewModel extends BaseViewModel {
    get observing() {
      return this.isObserving;
    }

    observe() {
      events.push('observe');
      this.collect({ cancel() { events.push('cancel:a'); } });
      this.collect({ cancel() { events.push('cancel:b'); } });
    }
  }

  const vm = new SampleViewModel();
  assert.equal(vm.observing, false);
  vm.startObserving();
  vm.startObserving();
  assert.equal(vm.observing, true);
  assert.deepEqual(events, ['observe']);

  vm.stopObserving();
  vm.stopObserving();
  assert.equal(vm.observing, false);
  assert.deepEqual(events, ['observe', 'cancel:a', 'cancel:b']);

  vm.startObserving();
  assert.equal(vm.observing, true);
  assert.deepEqual(events, ['observe', 'cancel:a', 'cancel:b', 'observe']);
});

import assert from 'node:assert/strict';
import { test } from 'node:test';
import { resolveProfileMenu } from '../entry/src/main/ets/feature/profile/ProfileActions.ts';

const noop = () => {};

test('游客主页仅显示已接入的入口，搜索与标签管理同时可用时才显示分隔线', () => {
  const search = { onOpenSearch: noop };
  const tags = { onOpenTagManagement: noop };
  const auth = { onOpenAuth: noop };
  const settings = { onOpenSettings: noop };

  // 穷举 16 种组合，登录和设置不应影响内容分组。
  for (const content of [{}, search, tags, { ...search, ...tags }]) {
    const count = Object.keys(content).length;
    for (const other of [{}, auth, settings, { ...auth, ...settings }]) {
      const actions = { onBack: noop, ...content, ...other };
      const menu = resolveProfileMenu(() => actions);
      const visible = Object.keys(menu).filter(key => typeof menu[key] === 'function');
      assert.deepEqual(visible.sort(), Object.keys(actions).sort());
      assert.equal(menu.showContentEntries, count > 0, visible.join(', '));
      assert.equal(menu.showContentDivider, count === 2, visible.join(', '));
    }
  }
});

test('复用的操作行触发最新回调，撤下入口后旧点击不再触发', () => {
  const calls = [];
  const actions = version => ({
    onBack: () => calls.push(version + '返回'),
    onOpenAuth: () => calls.push(version + '登录'),
    onOpenSearch: () => calls.push(version + '搜索'),
    onOpenTagManagement: () => calls.push(version + '标签'),
    onOpenSettings: () => calls.push(version + '设置')
  });
  let current = actions('旧');
  // 保留首次绑定的函数，模拟 ArkUI 复用操作行时的 @Event。
  const menu = resolveProfileMenu(() => current);
  const clicks = [menu.onOpenAuth, menu.onOpenSearch, menu.onOpenTagManagement, menu.onOpenSettings];
  current = actions('新');
  menu.onBack();
  clicks.forEach(click => click());
  assert.deepEqual(calls, ['新返回', '新登录', '新搜索', '新标签', '新设置']);

  current = { onBack: noop };
  clicks.forEach(click => click());
  assert.equal(calls.length, 5);
});

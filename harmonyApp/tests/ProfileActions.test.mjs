import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';

const noop = () => {};
const screen = new URL('../entry/src/main/ets/feature/profile/ProfileScreen.ets', import.meta.url);
// Node 不渲染 ArkUI。保留页面的条件分支和事件绑定，去掉容器语法与样式。
const builders = readFileSync(screen, 'utf8').match(/@Builder[\s\S]*?(?=^})/m)[0]
  .replaceAll('@Builder', '')
  .replace(/^\s*(Scroll|Column)\(.*\) \{/gm, '$1(); {')
  .replace(/^\s*\..*$/gm, '');

function render(actions, identity = null) {
  let header;
  const entries = [];
  const clicks = [];
  const page = runInNewContext(`new class { ${builders} }`, {
    Scroll: noop, $r: noop,
    PageTopBar({ title, onBack }) {
      assert.equal(title, '个人主页');
      clicks.push(onBack);
    },
    Column: () => entries.push('分组'),
    Divider: () => entries.push('分隔线'),
    // 菜单从身份卡片之后开始，排除页面容器。
    ProfileHeaderCard: props => { header = props; entries.length = 0; },
    ActionRow({ title, onAction }) {
      entries.push(title);
      clicks.push(onAction);
    }
  });
  page.actions = actions;
  page.identity = identity;
  page.build();
  return { page, entries, clicks, header };
}

test('游客主页仅显示已接入的入口，搜索与标签管理同时可用时才显示分隔线', () => {
  const content = [
    [{}, []],
    [{ onOpenSearch: noop }, ['分组', '查看聊天记录']],
    [{ onOpenTagManagement: noop }, ['分组', '标签管理']],
    [{ onOpenSearch: noop, onOpenTagManagement: noop }, ['分组', '查看聊天记录', '分隔线', '标签管理']]
  ];
  // 穷举 16 种组合，登录和设置不应影响内容分组。
  for (const [actions, expected] of content) {
    for (const onOpenAuth of [undefined, noop]) {
      for (const onOpenSettings of [undefined, noop]) {
        const { entries } = render({ onBack: noop, ...actions, onOpenAuth, onOpenSettings });
        assert.deepEqual(entries, [
          ...(onOpenAuth ? ['登录/注册'] : []), ...expected, ...(onOpenSettings ? ['设置'] : [])
        ]);
      }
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
  // 保留首次绑定的函数，模拟 ArkUI 复用操作行时的 @Event。
  const { page, clicks } = render(actions('旧'));
  page.actions = actions('新');
  clicks.forEach(click => click());
  assert.deepEqual(calls, ['新返回', '新登录', '新搜索', '新标签', '新设置']);

  page.actions = { onBack: noop };
  clicks.forEach(click => click());
  assert.equal(calls.length, 5);
});

test('已登录身份即使收到游客入口也不显示登录行', () => {
  const { entries } = render({ onBack: noop, onOpenAuth: noop, onOpenSearch: noop }, { signedIn: true });
  assert.deepEqual(entries, ['分组', '查看聊天记录']);
});

test('只有已登录身份行可以进入个人信息，空地址回退默认头像', () => {
  const actions = { onBack: noop, onOpenProfileInfo: noop };
  for (const identity of [null, { signedIn: false, avatarPath: null }]) {
    const { header } = render(actions, identity);
    assert.equal(header.onOpenProfileInfo, undefined);
    assert.equal(header.avatarPath, undefined);
  }
  const { header } = render(actions, { signedIn: true, avatarPath: '/cache/avatar.jpg' });
  assert.equal(header.onOpenProfileInfo, noop);
  assert.equal(header.avatarPath, '/cache/avatar.jpg');
});

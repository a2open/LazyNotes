import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';
import './arktsLoader.mjs';

const { ProfileError, ProfileSyncStatus } = await import('../entry/src/main/ets/core/generated/SharedEnums.ts');

const noop = () => {};
const screenSource = readFileSync(
  new URL('../entry/src/main/ets/feature/profile/ProfileScreen.ets', import.meta.url),
  'utf8'
);
const labelFn = stripTypeScriptTypes(
  screenSource.match(/export function profileSyncStatusLabel[\s\S]*?^\}/m)[0]
    .replace(/^export\s+/, '')
);
// Node 不渲染 ArkUI。保留页面的条件分支和事件绑定，去掉容器语法与样式。
const builders = screenSource.match(/@Builder[\s\S]*?(?=^})/m)[0]
  .replaceAll('@Builder', '')
  .replace(/^\s*(Scroll|Column)\(.*\) \{/gm, '$1(); {')
  .replace(/^\s*\..*$/gm, '');

function render(actions, identity = null, syncStatus = null, error = null) {
  let header;
  const entries = [];
  const rows = [];
  const texts = [];
  const clicks = [];
  const page = runInNewContext(`${labelFn}\nnew class { ${builders} }`, {
    Scroll: noop, $r: noop, ProfileSyncStatus, ProfileError,
    PageTopBar({ title, onBack }) {
      assert.equal(title, '个人主页');
      clicks.push(onBack);
    },
    Column: () => entries.push('分组'),
    Divider: () => entries.push('分隔线'),
    Text(content) {
      texts.push(content);
    },
    // 菜单从身份卡片之后开始，排除页面容器。
    ProfileHeaderCard: props => { header = props; entries.length = 0; },
    ActionRow(props) {
      entries.push(props.title);
      rows.push(props);
      clicks.push(props.onAction);
    }
  });
  page.actions = actions;
  page.identity = identity;
  page.syncStatus = syncStatus;
  page.error = error;
  page.build();
  return { page, entries, rows, texts, clicks, header };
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

test('已登录身份即使收到游客入口也不显示登录行，同步行按状态展示文案与禁用态', () => {
  const signedIn = { signedIn: true };
  const actions = {
    onBack: noop,
    onOpenAuth: noop,
    onReauthenticate: noop,
    onRequestManualSync: noop,
    onOpenSearch: noop
  };
  const idle = render(actions, signedIn, ProfileSyncStatus.Idle);
  assert.deepEqual(idle.entries, ['手动同步', '分组', '查看聊天记录']);
  assert.equal(idle.rows[0].trailingText, '已同步');
  assert.equal(idle.rows[0].actionEnabled, true);

  const syncing = render(actions, signedIn, ProfileSyncStatus.Syncing);
  assert.equal(syncing.rows[0].title, '手动同步');
  assert.equal(syncing.rows[0].trailingText, '同步中…');
  assert.equal(syncing.rows[0].actionEnabled, false);

  const offline = render(actions, signedIn, ProfileSyncStatus.Offline);
  assert.equal(offline.rows[0].trailingText, '离线');
  assert.equal(offline.rows[0].actionEnabled, true);

  const failed = render(actions, signedIn, ProfileSyncStatus.Failed);
  assert.equal(failed.rows[0].title, '重试同步');
  assert.equal(failed.rows[0].trailingText, '同步失败');
  assert.equal(failed.rows[0].actionEnabled, true);

  const reauth = render(
    actions,
    signedIn,
    ProfileSyncStatus.ReauthenticationRequired,
    ProfileError.SyncUnavailable
  );
  assert.deepEqual(reauth.entries, ['重新登录', '手动同步', '分组', '查看聊天记录']);
  assert.equal(reauth.rows[0].trailingText, '会话已失效');
  assert.equal(reauth.rows[1].trailingText, '请重新登录');
  assert.deepEqual(reauth.texts, ['当前不可同步，请检查网络或重新登录']);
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

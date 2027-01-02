import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { context as pickerContext, fixture as avatarPickerFixture } from './avatarPickerFixture.mjs';
import { loadWithNativeStub } from './arktsLoader.mjs';

// Node 不渲染 ArkUI。替换目的页的内容区和系统 API，保留 Route 的修饰器链、销毁逻辑和时区监听。
async function loadRoutes() {
  const kits = 'data:text/javascript,export const bundleManager = {}, KeyboardAvoidMode = { OFFSET: "offset", RESIZE: "resize" }, commonEventManager = {}, BusinessError = null, hilog = {warn(){},error(){}}';
  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      if (specifier === '@kit.AbilityKit' || specifier === '@kit.ArkUI' || specifier === '@kit.BasicServicesKit' || specifier === '@kit.PerformanceAnalysisKit') {
        return { url: kits, shortCircuit: true };
      }
      return nextResolve(specifier, context);
    },
    load(url, context, nextLoad) {
      const result = nextLoad(url, context);
      if (!url.endsWith('Route.ets')) return result;
      const source = result.source
        .replace(/@ComponentV2\s+export\s+struct\b/, 'export class')
        .replace(/(?:@(?:Require|Once)\s+)*@Param\s+(\w+)\s*:([^=;]+)=\s*([^;]+);/g,
          '$1:$2 = (globalThis.__arkuiParams && "$1" in globalThis.__arkuiParams ? globalThis.__arkuiParams.$1 : $3);')
        .replace(/@(?:Event|Local|Param|Builder)\b/g, '')
        .replace(/^import\s*\{\s*(?:\w+Screen|NoteTagEditor)\s*\}\s*from .*$/gm, '')
        .replace(/\b(?:Timeline|Profile|ProfileInfo|Search|TagManagement|Auth|Settings|AccountSecurity)Screen\(/g, 'this.onRenderScreen?.(')
        .replace(/NoteTagEditor\(/g, 'this.onRenderSheet?.(')
        // 以同级的右括号为边界，执行向 Screen 传参的求值并替换为 destination 桩对象。
        .replace(/^([ \t]*)NavDestination\(\)\s*\{([\s\S]*?)^\1\}/m, '$1{$2}\n$1this.destination');
      return { ...result, source };
    }
  });
  try {
    const { commonEventManager } = await import(kits);
    const { kn, TimelineRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/timeline/TimelineRoute');
    const { AuthRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/auth/AuthRoute');
    const { SettingsRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/settings/SettingsRoute');
    const { AccountSecurityRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/settings/AccountSecurityRoute');
    const { ProfileInfoRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/profile/ProfileInfoRoute');
    const { ProfileRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/profile/ProfileRoute');
    const { SearchRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/search/SearchRoute');
    const { TagManagementRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/tags/TagManagementRoute');
    return { kn, TimelineRoute, AuthRoute, SettingsRoute, AccountSecurityRoute, ProfileRoute, ProfileInfoRoute, SearchRoute, TagManagementRoute, commonEventManager };
  } finally {
    hook.deregister();
  }
}

const { kn, TimelineRoute, AuthRoute, SettingsRoute, AccountSecurityRoute, ProfileRoute, ProfileInfoRoute, SearchRoute, TagManagementRoute, commonEventManager } = await loadRoutes();
const { AppContainer } = await loadWithNativeStub('../entry/src/main/ets/core/state/AppContainer');
const { SelectedNoteResult } = await import('../entry/src/main/ets/feature/search/SelectedNoteResult.ts');
const { AppDestination } = await import('../entry/src/main/ets/navigation/AppDestination.ts');
const { createAppNavigation, createIndex, mountIndex } = await import('./navigationHarness.mjs');
globalThis.SheetSize = { FIT_CONTENT: 2 };
globalThis.SheetKeyboardAvoidMode = { NONE: 0, TRANSLATE_AND_SCROLL: 3 };
globalThis.$r = key => key;

function mount(Route, context, params = {}) {
  globalThis.__arkuiParams = params;
  let route;
  try {
    route = Object.assign(new Route(), params);
  } finally {
    globalThis.__arkuiParams = undefined;
  }
  route.getUIContext = () => context;
  let screenProps;
  route.onRenderScreen = props => { screenProps = props; };
  const events = {
    bindSheet(visible, builder, options) {
      this.options = options;
      if (visible) builder.call(route);
      return this;
    },
    hideTitleBar(hidden) { this.titleBarHidden = hidden; return this; },
    render() { this.sheet = undefined; route.build(); return screenProps; },
    get screenProps() { return screenProps; },
    onResult(callback) { this.result = callback; return this; },
    backPressed: () => false,
    onBackPressed(callback) { this.backPressed = callback; return this; },
    onShown(callback) { this.show = callback; return this; },
    onHidden(callback) { this.hide = callback; return this; },
    destroy() { route.aboutToDisappear(); }
  };
  route.destination = events;
  route.onRenderSheet = props => { events.sheet = props; };
  route.aboutToAppear?.();
  route.build();
  assert.equal(events.titleBarHidden, true, Route.name + ' 使用自定义顶栏时应隐藏系统标题栏');
  assert.equal(typeof events.show, 'function', Route.name + ' 未绑定 onShown');
  assert.equal(typeof events.hide, 'function', Route.name + ' 未绑定 onHidden');
  return events;
}

const INITIAL_TIMELINE = {
  viewState: { name: 'Loading' }, rows: [], showReadErrorBanner: false, loading: true,
  writing: false, canWrite: false, editingId: null, confirmation: null, error: null,
  readyScrollRequest: null, highlightedId: null
};
const INITIAL_PROFILE = {
  identity: { signedIn: false }, stats: null, syncStatus: { name: 'Idle' }, error: null,
  canEditProfile: false, uploadingAvatar: false, nicknameDraft: null, savingNickname: false,
  canSaveNickname: false, signOutDialog: null, deleteAccountDialog: null, deletionPostponed: false
};
const INITIAL_TAGS = {
  viewState: { name: 'Loading' }, tags: [], dialog: null, error: null,
  loading: true, readFailed: false, writing: false, canConfirm: false, showReadErrorBanner: false
};
const INITIAL_SEARCH = {
  viewState: { name: 'Loading' }, keyword: '', results: [], availableTags: [], selectedIds: [],
  canSelectResult: false, showReadErrorBanner: false, tagsFailed: false, untagged: false,
  dates: { period: { name: 'All' } }, invalidDates: false
};
const INITIAL_AUTH = {
  title: '登录', mode: { name: 'Login' }, email: '', password: '', verificationCode: '',
  nickname: '', nicknameTooLong: false, avatarPath: null, inputsEnabled: true,
  sendCodeLabel: '获取验证码', canSendCode: false, submitLabel: '登录', canSubmit: false,
  submitting: false, error: null
};

// 在原生边界分别跟踪会话与订阅，避免隐藏时误关闭会话也通过检查。
function trackSessions(snapshot = {}) {
  const sessions = [];
  function create(...args) {
    assert.deepEqual(args, [], '页面创建会话时不应传入持久目录');
    const store = {
      active: 0, closed: false, snapshot,
      refreshTime() {},
      close() {
        assert.equal(this.active, 0, '会话关闭前应退订');
        this.closed = true;
      }
    };
    sessions.push(store);
    return store;
  }
  function observe(store) {
    assert.equal(store.closed, false);
    store.active++;
    return { cancel() { store.active--; } };
  }
  return { sessions, create, observe };
}

const guest = { isSessionReady: true, sessionKey: null };

function createFixture() {
  const listeners = new Set();
  Object.assign(commonEventManager, {
    Support: { COMMON_EVENT_TIMEZONE_CHANGED: 'timezone' },
    createSubscriberSync: () => ({}),
    subscribe: subscriber => listeners.add(subscriber),
    unsubscribe: subscriber => listeners.delete(subscriber)
  });
  const timeline = trackSessions(INITIAL_TIMELINE);
  const profile = trackSessions(INITIAL_PROFILE);
  const tags = trackSessions(INITIAL_TAGS);
  let identityObserver;
  kn.createTimelineStore = (_account, replaceDraft, ...args) => {
    assert.equal(typeof replaceDraft, 'function');
    return Object.assign(timeline.create(...args), { replaceDraft });
  };
  kn.observeTimeline = timeline.observe;
  kn.observeAccountIdentity = (_account, receive) => {
    assert.equal(identityObserver, undefined);
    identityObserver = receive;
    return { cancel() { identityObserver = undefined; } };
  };
  kn.observeSessionNavigation = (_account, receive) => {
    receive(guest);
    return { cancel() {} };
  };
  kn.observeGuestMergeDialog = (_account, receive) => {
    receive(null);
    return { cancel() {} };
  };
  kn.createProfileStore = (_account, observeStats, observeExitDialogs, ...args) => {
    assert.equal(typeof observeExitDialogs, 'boolean');
    assert.equal(typeof observeStats, 'boolean');
    return Object.assign(profile.create(...args), { observeStats, observeExitDialogs });
  };
  kn.observeProfile = profile.observe;
  kn.createTagManagementStore = (_account, ...args) => tags.create(...args);
  kn.observeTagManagement = tags.observe;
  return {
    timeline: timeline.sessions,
    profile: profile.sessions,
    tags: tags.sessions,
    listeners,
    identityObserver: () => identityObserver
  };
}

test('首页在打开个人主页或搜索前清除输入焦点', () => {
  createFixture();
  const home = new TimelineRoute();
  const calls = [];
  home.getUIContext = () => ({
    getFocusController: () => ({ clearFocus: () => calls.push('clearFocus') })
  });
  home.onOpenProfile = () => calls.push('openProfile');

  home.onOpenSearch = () => calls.push('openSearch');
  home.actions.onOpenProfile();
  home.actions.onOpenSearch();
  assert.deepEqual(calls, ['clearFocus', 'openProfile', 'clearFocus', 'openSearch']);
  home.model.close();
});

test('时间线往返个人主页，只有可见页面订阅，出栈释放会话', () => {
  const { timeline, profile, listeners } = createFixture();
  const home = mount(TimelineRoute);
  assert.equal(timeline.length, 1);
  const [store] = timeline;
  assert.equal(store.active, 0);
  home.show();
  assert.equal(store.active, 1);
  for (let visit = 0; visit < 2; visit++) {
    home.hide();
    assert.equal(store.active, 0, '离开时间线应退订');
    assert.equal(listeners.size, 0, '离开时间线应停止时区监听');
    assert.equal(store.closed, false);
    const page = mount(ProfileRoute);
    assert.equal(profile.length, visit + 1);
    const guest = profile[visit];
    assert.equal(guest.active, 0);
    page.show();
    page.show();
    assert.equal(guest.observeStats, true);
    assert.equal(guest.active, 1);

    // 个人主页在栈顶时切到后台，再恢复到同一会话。
    page.hide();
    assert.equal(guest.active, 0, '个人主页进入后台应退订');
    assert.equal(guest.closed, false);
    page.show();
    assert.equal(guest.active, 1);
    assert.equal(profile.length, visit + 1);
    assert.equal(store.active, 0);

    page.hide();
    assert.equal(guest.active, 0, '返回时间线前应退订统计');
    home.show();
    page.destroy();
    assert.equal(guest.closed, true, '个人主页出栈应关闭会话');
    assert.equal(store.active, 1);
    assert.equal(listeners.size, 1);
    assert.equal(timeline.length, 1);
  }
  home.hide();
  home.destroy();
  assert.equal(store.active, 0);
  assert.equal(store.closed, true);
});

test('时间线切换前后台不重复订阅，可见时直接销毁也会释放订阅和时区监听', () => {
  const { timeline, listeners } = createFixture();
  const home = mount(TimelineRoute);
  home.show();
  home.show();
  const [store] = timeline;
  assert.equal(store.active, 1);
  assert.equal(listeners.size, 1);
  home.hide();
  assert.equal(store.active, 0);
  assert.equal(listeners.size, 0);
  home.show();
  assert.equal(timeline.length, 1);
  assert.equal(store.active, 1);
  assert.equal(listeners.size, 1);
  home.destroy();
  assert.equal(store.active, 0);
  assert.equal(store.closed, true);
  assert.equal(listeners.size, 0);
});

test('从个人主页进入标签管理，切换前后台后仍复用同一会话，返回时释放', () => {
  const { profile, tags } = createFixture();
  const guest = mount(ProfileRoute);
  guest.show();
  guest.hide();
  const page = mount(TagManagementRoute);
  assert.equal(tags.length, 1);
  const [store] = tags;
  assert.equal(store.active, 0);
  page.show();
  page.show();
  assert.equal(store.active, 1);
  assert.equal(profile[0].active, 0);
  page.hide();
  assert.equal(store.active, 0);
  assert.equal(store.closed, false);
  page.show();
  assert.equal(tags.length, 1);
  assert.equal(store.active, 1);
  page.hide();
  guest.show();
  page.destroy();
  assert.equal(store.closed, true);
  assert.equal(profile.length, 1);
  assert.equal(profile[0].active, 1);
  guest.destroy();
});

test('标签管理目的页将弹窗快照、错误信息与全部交互动作透传给展示页', () => {
  const calls = [];
  let receive;
  kn.createTagManagementStore = () => ({
    snapshot: INITIAL_TAGS,
    retryRead() { calls.push('retry'); },
    requestRename(id) { calls.push(['requestRename', id]); },
    updateName(name) { calls.push(['updateName', name]); },
    requestDelete(id) { calls.push(['requestDelete', id]); },
    dismiss() { calls.push('dismiss'); },
    confirmRename() { calls.push('confirmRename'); },
    confirmDelete() { calls.push('confirmDelete'); },
    close() { calls.push('close'); }
  });
  kn.observeTagManagement = (_, observer) => {
    receive = observer;
    return { cancel() { receive = undefined; } };
  };

  const page = mount(TagManagementRoute, undefined, { onBack: () => calls.push('back') });
  page.show();

  const tag = { id: 'tag-1', name: '工作', count: 3 };
  receive({
    tags: [tag],
    sharesTagsWith: () => false,
    viewState: { name: 'Success' },
    showReadErrorBanner: true,
    loading: false,
    readFailed: true,
    writing: false,
    canConfirm: false,
    error: { name: 'NameConflict' },
    dialog: { kind: { name: 'Rename' }, tag, renameInput: '灵感' }
  });
  const screenProps = page.render();

  assert.deepEqual(screenProps.tags, [tag]);
  assert.equal(screenProps.viewState, 'Success');
  assert.equal(screenProps.showReadErrorBanner, true);
  assert.equal(screenProps.loading, false);
  assert.equal(screenProps.readFailed, true);
  assert.equal(screenProps.dialogKind, 'Rename');
  assert.equal(screenProps.renameInput, '灵感');
  assert.equal(screenProps.deleteTarget, tag);
  assert.equal(screenProps.error, 'NameConflict');

  screenProps.actions.onBack();
  screenProps.actions.onRetryRead();
  screenProps.actions.onRequestRename('tag-1');
  screenProps.actions.onUpdateRenameInput('新名字');
  screenProps.actions.onRequestDelete('tag-1');
  screenProps.actions.onDismissDialog();
  screenProps.actions.onConfirmRename();
  screenProps.actions.onConfirmDelete();
  page.destroy();

  assert.deepEqual(calls, [
    'back',
    'retry',
    ['requestRename', 'tag-1'],
    ['updateName', '新名字'],
    ['requestDelete', 'tag-1'],
    'dismiss',
    'confirmRename',
    'confirmDelete',
    'close'
  ]);
});

test('写入期间拦截系统关闭，保存成功直接退场，新面板可独立关闭', () => {
  createFixture();
  let cleared = false;
  const home = mount(TimelineRoute, {
    getFocusController: () => ({ clearFocus: () => { cleared = true; } })
  });
  home.show();
  assert.equal(home.sheet, undefined);
  home.screenProps.actions.onEditTags('note-1');
  home.render();
  assert.equal(cleared, true);
  assert.equal(home.options.height, SheetSize.FIT_CONTENT);
  assert.equal(home.options.detents, undefined);
  assert.equal(home.options.dragBar, false);
  assert.equal(home.sheet.noteId, 'note-1');
  home.sheet.onWritingChange(true);
  home.options.onWillDismiss();
  home.render();
  assert.equal(home.sheet.noteId, 'note-1');
  home.sheet.onDismiss();
  home.render();
  assert.equal(home.sheet, undefined);
  home.screenProps.actions.onEditTags('note-2');
  home.render();
  assert.equal(home.sheet.noteId, 'note-2');
  home.options.onWillDismiss();
  home.render();
  assert.equal(home.sheet, undefined);
  home.screenProps.actions.onEditTags('note-3');
  home.render();
  home.sheet.onWritingChange(true);
  home.sheet.onWritingChange(false);
  home.options.onWillDismiss();
  home.render();
  assert.equal(home.sheet, undefined);
  home.destroy();
});

test('标签面板自适应高度显示，关闭半模态自带键盘避让由 KeyboardPadding 接管', () => {
  createFixture();
  const home = mount(TimelineRoute, {
    getFocusController: () => ({ clearFocus() {} })
  });
  home.show();
  home.screenProps.actions.onEditTags('note-1');
  home.render();
  assert.equal(home.options.height, SheetSize.FIT_CONTENT);
  assert.equal(home.options.keyboardAvoidMode, SheetKeyboardAvoidMode.NONE);
  home.destroy();
});

test('搜索页不监听时区，隐藏后复用会话，出栈先退订再关闭', () => {
  const search = trackSessions(INITIAL_SEARCH);
  const { listeners } = createFixture();
  kn.createSearchStore = (_account, id) => {
    assert.equal(id, null);
    return search.create();
  };
  kn.observeSearch = search.observe;
  const page = mount(SearchRoute);
  assert.equal(search.sessions.length, 1);
  const [store] = search.sessions;
  assert.equal(store.active, 0);
  page.show();
  page.show();
  assert.equal(listeners.size, 0);
  assert.equal(store.active, 1);
  page.hide();
  assert.equal(store.active, 0);
  assert.equal(store.closed, false);
  page.show();
  assert.equal(store.active, 1);
  assert.equal(search.sessions.length, 1);
  assert.equal(listeners.size, 0);
  page.destroy();
  assert.equal(listeners.size, 0);
  assert.equal(store.closed, true);
});

test('刷新沿用共享结果状态，已有结果时提示重试，首次失败展示失败页', () => {
  let publish;
  const calls = [];
  kn.createSearchStore = () => ({
    snapshot: INITIAL_SEARCH,
    updateKeyword: text => calls.push(text),
    retryRead: () => calls.push('retry'),
    reset: () => calls.push('reset'),
    refreshTime() {},
    close() {}
  });
  const results = [{ id: '2' }, { id: '1' }];
  const filters = {
    dates: { period: { name: 'All' } }, availableTags: [], showReadErrorBanner: false,
    tagsFailed: false, untagged: false, invalidDates: false, canSelectResult: false,
    sharesTagsWith: () => true, sharesSelectionWith: () => true
  };
  const initial = { keyword: '', results, selectedIds: [], viewState: { name: 'Success' }, sharesResultsWith: () => false };
  kn.observeSearch = (_, observer) => {
    publish = state => observer(Object.setPrototypeOf(state, filters));
    publish(initial);
    return { cancel() {} };
  };
  const page = mount(SearchRoute);
  assert.equal(page.screenProps.viewState, 'Loading');
  page.show();
  assert.equal(page.render().viewState, 'Success');
  assert.equal(page.screenProps.results, results);
  page.screenProps.onUpdateKeyword('湖');
  page.screenProps.onUpdateKeyword('湖边');
  // 原生层只更新条件时不应再次跨语言取出旧数组。
  const pending = {
    keyword: '湖边', loading: true, viewState: initial.viewState, sharesResultsWith: () => true,
    get selectedIds() { assert.fail('重复读取已选标签'); },
    get results() { assert.fail('旧数组被重复读取'); }
  };
  publish(pending);
  assert.equal(page.render().keyword, '湖边');
  assert.equal(page.screenProps.viewState, 'Success');
  assert.equal(page.screenProps.results, results);
  publish({ keyword: '湖边', readFailed: true, viewState: initial.viewState,
    showReadErrorBanner: true, sharesResultsWith: () => true });
  assert.equal(page.render().viewState, 'Success');
  assert.equal(page.screenProps.showReadErrorBanner, true);
  assert.equal(page.screenProps.results, results);
  page.screenProps.onRetryRead();
  assert.equal(page.render().keyword, '湖边');
  publish({ keyword: '湖边', tagsFailed: true, viewState: initial.viewState, results: [], sharesResultsWith: () => false });
  assert.equal(page.render().viewState, 'Success', '标签读取中断不能误报零匹配');
  assert.equal(page.screenProps.tagsFailed, true);
  assert.equal(page.screenProps.showReadErrorBanner, false);
  publish({ keyword: '湖边', viewState: { name: 'Failure' }, readFailed: true, sharesResultsWith: () => true });
  assert.equal(page.render().viewState, 'Failure');
  assert.equal(page.screenProps.showReadErrorBanner, false);
  publish({ keyword: '湖边', viewState: { name: 'Empty' }, results: [], sharesResultsWith: () => false });
  assert.equal(page.render().viewState, 'Empty');
  page.screenProps.onResetFilters();
  publish({ ...initial, sharesResultsWith: () => false });
  assert.equal(page.render().keyword, '');
  assert.deepEqual(page.screenProps.results.map(row => row.id), ['2', '1']);
  assert.deepEqual(calls, ['湖', '湖边', 'retry', 'reset']);
  page.destroy();
});

test('气泡标签和管理行传递稳定 ID，普通搜索不带预选', () => {
  createFixture();
  const calls = [];
  const home = new TimelineRoute();
  home.getUIContext = () => ({ getFocusController: () => ({ clearFocus() {} }) });
  home.onOpenSearch = id => calls.push(id);
  home.actions.onOpenTagSearch('tag-1');
  home.actions.onOpenSearch();
  const tags = new TagManagementRoute();
  tags.onOpenTagSearch = id => calls.push(id);
  tags.actions.onSelectTag('tag-2');
  assert.deepEqual(calls, ['tag-1', null, 'tag-2']);
  home.model.close();
  tags.model.close();
});

test('标签预选仅在创建时传入，日期按公历分量提交，恢复时重新校准日期筛选', () => {
  const { listeners } = createFixture();
  const calls = [];
  let publish;
  kn.SearchPeriod = { Custom: { name: 'Custom' }, Today: { name: 'Today' } };
  kn.searchDay = (year, month, day) => ({ year, month, day });
  kn.createSearchStore = (_account, id) => {
    calls.push(id);
    return {
      snapshot: INITIAL_SEARCH,
      toggleTag: id => calls.push(id),
      toggleUntagged: () => calls.push('untagged'),
      setDates: (...args) => calls.push(args),
      refreshTime: () => calls.push('refresh'),
      close() {}
    };
  };
  const availableTags = [{ id: 'work', name: '工作', count: 2 }];
  const initial = {
    availableTags, selectedIds: ['work'], results: [], dates: { period: kn.SearchPeriod.Today },
    sharesResultsWith: () => true, sharesTagsWith: () => false, sharesSelectionWith: () => false
  };
  kn.observeSearch = (_, observer) => {
    publish = observer;
    publish(initial);
    return { cancel() {} };
  };
  const page = mount(SearchRoute, undefined, { initialTagId: 'work' });
  page.show();
  const screen = page.render();
  assert.equal(screen.period, 'Today');
  assert.deepEqual(screen.selectedIds, ['work']);
  screen.onToggleTag('idea');
  screen.onToggleUntagged();
  const start = { year: 2026, month: 12, day: 31 };
  const end = { year: 2027, month: 1, day: 1 };
  screen.onUpdateDateFilter('Custom', start, null);
  publish({
    ...initial, invalidDates: true, sharesTagsWith: () => true, sharesSelectionWith: () => true,
    get availableTags() { assert.fail('重复读取候选标签'); }
  });
  assert.equal(page.render().period, 'Custom');
  assert.equal(page.screenProps.availableTags, availableTags);
  publish({ ...initial, selectedIds: ['idea'], sharesTagsWith: () => true, sharesSelectionWith: () => false });
  assert.deepEqual(page.render().selectedIds, ['idea']);
  screen.onUpdateDateFilter('Custom', start, end);
  assert.equal(listeners.size, 0);
  page.hide();
  assert.equal(listeners.size, 0);
  page.show();
  assert.equal(listeners.size, 0);
  page.destroy();
  assert.deepEqual(calls, ['work', 'refresh', 'idea', 'untagged', [kn.SearchPeriod.Custom, start, null],
    [kn.SearchPeriod.Custom, start, end], 'refresh']);
});

test('仅当前查询成功时可选择，旧结果的迟到点击被忽略', () => {
  createFixture();
  const selected = [];
  let publish;
  kn.createSearchStore = () => ({ snapshot: INITIAL_SEARCH, refreshTime() {}, close() {} });
  kn.observeSearch = (_, observer) => {
    publish = (canSelectResult, readFailed = false) => observer({
      viewState: { name: 'Success' }, dates: { period: { name: 'All' } },
      canSelectResult, readFailed, results: [{ id: 'note' }], availableTags: [], selectedIds: [],
      sharesResultsWith: () => true, sharesTagsWith: () => true, sharesSelectionWith: () => true
    });
    return { cancel() {} };
  };
  let props;
  const navigation = createAppNavigation({
    SearchRoute: params => { props = params; }
  }, class {
    clear() {}
    pushPath() {}
    pop() { selected.push('back'); }
    popToName(name, result) { selected.push({ name, result }); }
  });
  navigation.aboutToAppear();
  navigation.destination(AppDestination.Search, null);
  assert.equal('pathStack' in props, false);
  const page = mount(SearchRoute, undefined, props);
  assert.equal(page.screenProps.canSelectResult, false);
  page.show();
  publish(true);
  const click = page.render().onSelectNote;
  assert.equal(page.screenProps.canSelectResult, true);
  publish(false);
  click('note');
  assert.equal(page.render().canSelectResult, false);
  publish(false, true);
  click('note');
  assert.deepEqual(selected, []);
  publish(true);
  page.render().onSelectNote('note');
  assert.deepEqual(selected, [{ name: AppDestination.Timeline, result: new SelectedNoteResult('note') }]);
  assert.ok(selected[0].result instanceof SelectedNoteResult);
  page.render().onBack();
  assert.equal(selected[1], 'back');
  page.destroy();
  navigation.aboutToDisappear();
});

test('首页恢复前先提交定位，重复选择同一 ID 仍生效，普通返回保留草稿', () => {
  createFixture();
  const events = [];
  kn.createTimelineStore = () => ({
    snapshot: INITIAL_TIMELINE,
    locateNote: id => events.push(id), refreshTime: () => events.push('refresh'), close() {}
  });
  let publish;
  kn.observeTimeline = (_, observer) => {
    events.push('observe');
    publish = observer;
    return { cancel() {} };
  };
  const home = mount(TimelineRoute);
  home.show();
  const draft = home.screenProps.draft;
  draft.text = '保留输入';
  for (const id of ['target', null, 'target']) {
    home.hide();
    if (id !== null) home.result(new SelectedNoteResult(id));
    home.show();
    assert.equal(home.render().draft, draft);
    assert.equal(draft.text, '保留输入');
  }
  assert.deepEqual(events, [
    'refresh', 'observe',
    'target', 'refresh', 'observe',
    'refresh', 'observe',
    'target', 'refresh', 'observe'
  ]);
  // 其他页面回传同名字段时不能误触发定位。已恢复订阅后收到有效结果也能直接处理。
  home.result({ noteId: 'other' });
  home.result(undefined);
  assert.equal(events.length, 10);
  home.result(new SelectedNoteResult('target'));
  assert.equal(events.length, 11);
  assert.equal(events.at(-1), 'target');
  const state = {
    editingId: null, viewState: { name: 'Success' }, rows: [{ id: 'target' }],
    readyScrollRequest: null, highlightedId: null, error: null,
    sharesRowsWith: () => true
  };
  const request = { id: 'target', mode: { name: 'Locate' } };
  publish({ ...state, readyScrollRequest: request });
  assert.equal(home.render().scrollRequest, request);
  publish({ ...state, highlightedId: 'target' });
  assert.equal(home.render().highlightedId, 'target');
  assert.equal(home.screenProps.scrollRequest, null);
  publish({ ...state, error: { name: 'MissingNote' } });
  assert.equal(home.render().error, 'MissingNote');
  assert.equal(home.screenProps.highlightedId, null);
  home.destroy();
});

test('登录核验期间拦截系统返回和旧顶栏回调，后台失败后恢复返回', () => {
  let backs = 0;
  let current = { mode: { name: 'Login' }, canSubmit: true, submitting: false, error: null };
  let publish;
  kn.createAuthStore = () => ({
    snapshot: current,
    submit() {
      current = { ...current, canSubmit: false, submitting: true };
      publish(current);
    },
    close() {}
  });
  kn.observeAuth = (_, receive) => {
    publish = receive;
    receive(current);
    return { cancel() { publish = undefined; } };
  };
  const page = mount(AuthRoute, undefined, { onBack: () => backs++ });
  page.show();
  const { actions } = page.render();
  assert.equal(page.backPressed(), false);
  actions.onSubmit();
  // 提交后尚未重绘，系统和旧顶栏回调都应读取最新状态。
  assert.equal(page.backPressed(), true);
  actions.onBack();
  assert.equal(backs, 0);
  page.hide();
  page.show();
  assert.equal(page.backPressed(), true);
  page.hide();
  current = { ...current, canSubmit: true, submitting: false, error: { name: 'InvalidCredentials' } };
  page.show();
  assert.equal(page.backPressed(), false);
  actions.onBack();
  assert.equal(backs, 1);
  page.destroy();
});

test('认证页复用表单，隐藏时停止订阅，恢复倒计时并在出栈时释放输入', () => {
  const calls = [];
  let publish;
  let current = {
    mode: { name: 'Login' }, title: '登录', email: '', password: '', verificationCode: '',
    sendCodeLabel: '获取验证码', canSendCode: false, inputsEnabled: true, canSubmit: false,
    submitLabel: '登录', submitting: false, error: null
  };
  kn.createAuthStore = () => {
    calls.push('create');
    return {
      snapshot: current,
      updateEmail: email => calls.push(email),
      updatePassword: password => calls.push(password),
      switchMode: () => calls.push('switch'),
      updateVerificationCode: code => calls.push(code),
      sendVerificationCode: () => calls.push('send'),
      submit: () => calls.push('submit'),
      close: () => calls.push('close')
    };
  };
  kn.observeAuth = (_, receive) => {
    assert.equal(publish, undefined);
    publish = receive;
    receive(current);
    return { cancel() { calls.push('cancel'); publish = undefined; } };
  };
  const page = mount(AuthRoute, undefined, { onBack: () => calls.push('back') });
  assert.deepEqual(calls, ['create']);
  assert.equal(publish, undefined);
  page.show();
  page.show();
  const { actions, mode } = page.render();
  assert.equal(mode, 'Login');
  actions.onSubmit();
  actions.onUpdateEmail('tester@example.com');
  actions.onSwitchMode();
  actions.onSendVerificationCode();
  publish({ ...current, mode: { name: 'Register' }, sendCodeLabel: '发送中…' });
  assert.equal(page.backPressed(), false, '发码期间允许返回');
  page.hide();
  assert.equal(publish, undefined);

  current = {
    ...current, mode: { name: 'Register' }, title: '创建账号', sendCodeLabel: '32s 后重发',
    error: { name: 'InvalidVerificationCode' }, canSubmit: true
  };
  page.show();
  const form = page.render();
  assert.equal(form.mode, 'Register');
  assert.equal(form.sendCodeLabel, '32s 后重发');
  assert.equal(page.backPressed(), false, '倒计时期间允许返回');
  assert.equal(form.error, 'InvalidVerificationCode');
  actions.onUpdateVerificationCode('001234');
  actions.onUpdatePassword('Example123');
  actions.onSubmit();
  publish({ ...current, submitting: true, canSubmit: false, inputsEnabled: false, error: null });
  const pending = page.render();
  assert.equal(pending.inputsEnabled, false);
  assert.equal(pending.submitting, true);
  actions.onSubmit();
  actions.onBack();
  assert.equal(calls.includes('back'), false, '注册提交期间顶栏不能出栈');
  assert.equal(page.backPressed(), true);
  publish(current);
  assert.equal(page.render().submitting, false);
  assert.equal(page.backPressed(), false);
  actions.onBack();
  page.destroy();
  assert.equal(publish, undefined);
  actions.onSubmit();
  assert.deepEqual(calls, [
    'create', 'tester@example.com', 'switch', 'send', 'cancel', '001234', 'Example123',
    'submit', 'back', 'cancel', 'close'
  ]);
});

test('仅可认证的游客从个人主页打开登录，入栈前拦截未配置入口，取消登录弹回原页面', () => {
  const calls = [];
  let profile;
  let auth;
  createFixture();
  let configured = false;
  const accountStore = {
    get isConfigured() { return configured; },
    canOpenAuth: () => configured
  };
  const navigation = createAppNavigation({
    ProfileRoute: props => { profile = mount(ProfileRoute, undefined, props).render().actions; },
    AuthRoute: props => { auth = props; }
  }, class {
    clear() {}
    pushPath(path) {
      calls.push(path.name);
      if (path.name === AppDestination.Auth) {
        navigation.destination(path.name, path.param);
      }
    }
    pop() { calls.push('pop'); }
  });
  navigation.container = new AppContainer(accountStore);
  navigation.canOpenAuth = () => configured;
  navigation.aboutToAppear();
  calls.length = 0;

  navigation.destination(AppDestination.Profile, null);
  assert.equal(profile.onOpenAuth, undefined);
  // 即使旧回调尝试直达 Auth，守卫也会在入栈前拦截，避免推入空壳页面。
  navigation.navigator.currentScope().open(AppDestination.Auth);
  assert.deepEqual(calls, []);
  assert.equal(auth, undefined);

  configured = true;
  navigation.destination(AppDestination.Profile, null);
  profile.onOpenAuth();
  assert.ok(auth);
  auth.onBack();
  assert.deepEqual(calls, [AppDestination.Auth, 'pop']);
  navigation.aboutToDisappear();
});

function createSessionApp(configured) {
  const fixture = createFixture();
  const auth = trackSessions(INITIAL_AUTH);
  const accountStore = {
    isConfigured: configured,
    canOpenAuth: () => configured,
    confirmGuestMerge: () => {},
    dismissGuestMerge: () => {},
    requestSync: () => {},
    requestNoteSync: () => {},
    createChangePassword: () => { throw new Error('未配置改密桩'); }
  };
  kn.composerFeedback = text => ({ canSubmit: text.length > 0 });
  kn.createAuthStore = (_account, ...args) => auth.create(...args);
  kn.observeAuth = (store, receive) => {
    const subscription = auth.observe(store);
    const mode = { name: 'Login' };
    receive({ mode, canSubmit: true, submitting: false });
    store.submit = () => receive({ mode, canSubmit: false, submitting: true });
    return subscription;
  };
  // 弹窗入口先于会话导航挂载，独立于随后创建的目的页。
  const create = kn.createProfileStore;
  const observe = kn.observeProfile;
  const exits = trackSessions(INITIAL_PROFILE);
  let exitStore;
  kn.createProfileStore = (account, ...args) => {
    assert.equal(account, accountStore);
    if (exitStore) return create(account, ...args);
    assert.deepEqual(args, [false, true]);
    exitStore = exits.create();
    return exitStore;
  };
  let identity = { signedIn: false };
  kn.observeProfile = (store, receive) => {
    store.publish = state => receive({ identity, signOutDialog: null, deleteAccountDialog: null,
      syncStatus: { name: 'Idle' }, deletionPostponed: false, ...state });
    store.publish({});
    return store === exitStore ? exits.observe(store) : observe(store);
  };
  const app = mountIndex(kn, mount, {
    TimelineRoute, ProfileRoute, ProfileInfoRoute, AuthRoute, SettingsRoute, AccountSecurityRoute,
    SearchRoute, TagManagementRoute
  }, accountStore);
  const publish = app.publish;
  app.publish = session => {
    identity = { signedIn: session.sessionKey !== null };
    publish(session);
  };
  return { ...fixture, auth: auth.sessions, app, exitStore, accountStore };
}

test('会话同步返回时，Index 在首次显示时订阅并挂载导航容器', () => {
  const { profile } = createFixture();
  const accountStore = { isConfigured: false, canOpenAuth: () => false };
  let mountedNavigation = null;
  let mountedExit = null;
  let mountedMerge = null;
  const index = createIndex({
    AppNavigation: props => { mountedNavigation = props; },
    AccountExitDialogs: props => { mountedExit = props; },
    GuestMergeDialog: props => { mountedMerge = props; },
    $r: key => key,
    Stack: content => {
      content();
      return { width() { return this; }, height() { return this; }, backgroundColor() {} };
    }
  }, accountStore);
  assert.equal(index.model.session, null);
  index.aboutToAppear();
  assert.equal(index.model.session, guest);
  index.build();
  assert.equal(mountedNavigation.sessionKey, null);
  assert.equal(mountedExit.signOut, null);
  assert.equal(mountedExit.deletion, null);
  assert.equal(mountedMerge.dialog, null);
  index.aboutToDisappear();
  assert.equal(index.model.session, null);
  assert.equal(index.model.guestMergeDialog, null);
  assert.equal(profile[0].closed, true);
});

test('根导航保持单实例容器，同代次续期复用栈，销毁时释放订阅和弹窗', () => {
  const { app, exitStore } = createSessionApp(true);
  app.publish(guest);
  const navigator = app.navigator;
  assert.ok(navigator);
  assert.equal(app.navigationMountCount, 1);
  app.publish({ ...guest });
  assert.equal(app.navigator, navigator);
  assert.equal(app.navigationMountCount, 1);
  // 切号时不重建 Navigation 容器，只通过同一导航器清空旧栈并重建首页。
  app.publish({ isSessionReady: true, sessionKey: 'signed-in' });
  assert.equal(app.navigator, navigator);
  assert.equal(app.navigationMountCount, 1);
  app.destroy();
  assert.equal(app.model.session, null);
  assert.equal(app.navigator, null);
  assert.equal(exitStore.active, 0);
  assert.equal(exitStore.closed, true);
});

test('主页跟随资料状态，续跑注销清理优先于登录或重新登录，已登录提供手动同步', () => {
  const { app, profile } = createSessionApp(true);
  app.publish({ isSessionReady: true, sessionKey: 'active' });
  app.top.render().actions.onOpenProfile();
  let syncCalls = 0;
  profile[0].requestManualSync = () => { syncCalls++; };
  assert.equal(typeof app.top.render().actions.onRequestManualSync, 'function');
  app.top.render().actions.onRequestManualSync();
  assert.equal(syncCalls, 1);

  const expired = { syncStatus: { name: 'ReauthenticationRequired' } };
  profile[0].publish(expired);
  assert.equal(typeof app.top.render().actions.onReauthenticate, 'function');
  assert.equal(typeof app.top.render().actions.onRequestManualSync, 'function');
  profile[0].publish({ ...expired, deletionPostponed: true });
  assert.equal(app.top.render().actions.onReauthenticate, undefined);
  assert.equal(app.top.render().actions.onRequestManualSync, undefined);
  assert.equal(typeof app.top.render().actions.onRequestDeleteAccount, 'function');
  // 从主页继续清理时弹窗重新出现，冻结账号不应短暂显示重登或同步入口。
  const cleaning = { deleteAccountDialog: { cleanupStarted: true } };
  profile[0].publish({ ...expired, ...cleaning });
  assert.equal(app.top.render().actions.onReauthenticate, undefined);
  assert.equal(app.top.render().actions.onRequestManualSync, undefined);
  assert.equal(typeof app.top.render().actions.onRequestDeleteAccount, 'function');
  app.publish(guest);
  app.top.render().actions.onOpenProfile();
  assert.equal(app.top.render().actions.onRequestManualSync, undefined);
  profile[1].publish({ deletionPostponed: true });
  assert.equal(app.top.render().actions.onOpenAuth, undefined);
  let continued = false;
  profile[1].requestDeleteAccount = () => { continued = true; };
  app.top.render().actions.onRequestDeleteAccount();
  assert.equal(continued, true);
  profile[1].publish(cleaning);
  assert.equal(app.top.render().actions.onOpenAuth, undefined);
  profile[1].publish({});
  assert.equal(typeof app.top.render().actions.onOpenAuth, 'function');
  app.destroy();
});

test('根导航等待本地身份就绪，未配置的游客没有登录入口', () => {
  const { app, timeline, profile, listeners } = createSessionApp(false);
  assert.equal(timeline.length, 0);
  app.publish({ isSessionReady: false, sessionKey: null });
  assert.equal(timeline.length, 0);
  app.publish(guest);
  assert.equal(timeline.length, 1);
  app.top.render().actions.onOpenProfile();
  assert.equal(app.top.render().actions.onOpenAuth, undefined);
  app.destroy();
  assert.equal(timeline[0].closed, true);
  assert.equal(profile[0].closed, true);
  assert.equal(listeners.size, 0);
});

test('游客取消登录逐页返回，复用原主页、时间线和未发送草稿', () => {
  const { app, timeline, profile, auth } = createSessionApp(true);
  app.publish(guest);
  const home = app.top;
  const { draft, actions } = home.render();
  actions.onUpdateDraft('游客草稿');
  actions.onOpenProfile();
  const originalProfile = app.top;
  originalProfile.render().actions.onOpenAuth();
  app.top.render().actions.onBack();
  assert.equal(auth[0].closed, true);
  assert.equal(app.top, originalProfile);
  assert.equal(profile[0].active, 1);
  app.top.render().actions.onBack();
  assert.equal(profile[0].closed, true);
  assert.equal(app.top, home);
  assert.equal(home.render().draft, draft);
  assert.equal(draft.text, '游客草稿');
  assert.equal(timeline.length, 1);
  assert.equal(timeline[0].active, 1);
  app.destroy();
});

test('登录核验通过后释放游客栈和订阅，账号时间线不继承草稿', () => {
  const { app, timeline, profile, auth, listeners } = createSessionApp(true);
  app.publish(guest);
  const { draft, actions } = app.top.render();
  actions.onUpdateDraft('仅在游客页面保留');
  actions.onOpenProfile();
  app.top.render().actions.onOpenAuth();
  const form = app.top;
  form.render().actions.onSubmit();
  app.publish(guest);
  assert.equal(app.top, form);
  assert.equal(form.render().submitting, true);
  assert.equal(auth[0].active, 1);
  assert.equal(timeline.length, 1);
  assert.equal(timeline[0].closed, false);
  assert.equal(listeners.size, 0);

  app.publish({ isSessionReady: true, sessionKey: 'first' });
  for (const store of [timeline[0], profile[0], auth[0]]) {
    assert.equal(store.active, 0);
    assert.equal(store.closed, true);
  }
  assert.equal(timeline.length, 2);
  assert.equal(timeline[1].active, 1);
  assert.equal(listeners.size, 1);
  const account = app.top.render();
  assert.notEqual(account.draft, draft);
  assert.equal(account.draft.text, '');
  // 即使旧页面的回填回调迟到，也不能覆盖账号空间的新输入。
  account.actions.onUpdateDraft('账号草稿');
  timeline[0].replaceDraft('迟到的游客回填');
  assert.equal(account.draft.text, '账号草稿');
  account.actions.onOpenProfile();
  assert.equal(app.top.render().actions.onOpenAuth, undefined);
  app.destroy();
  assert.equal(timeline[1].closed, true);
  assert.equal(profile[1].closed, true);
});

test('同键续期复用账号栈，新代次和退出均重建时间线', () => {
  const { app, timeline, profile, listeners } = createSessionApp(true);
  const session = { isSessionReady: true, sessionKey: 'first' };
  app.publish(session);
  const home = app.top;
  home.render().actions.onUpdateDraft('账号草稿');
  home.render().actions.onOpenProfile();
  const page = app.top;
  app.publish({ ...session });
  assert.equal(app.top, page);
  assert.equal(profile.length, 1);
  assert.equal(profile[0].active, 1);
  page.render().actions.onBack();
  assert.equal(app.top, home);
  assert.equal(home.render().draft.text, '账号草稿');
  assert.equal(timeline.length, 1);

  app.publish({ isSessionReady: true, sessionKey: 'second' });
  assert.equal(timeline[0].closed, true);
  assert.equal(timeline[1].active, 1);
  assert.equal(app.top.render().draft.text, '');
  app.top.render().actions.onUpdateDraft('新会话草稿');
  app.publish(guest);
  assert.equal(timeline[1].closed, true);
  assert.equal(timeline.length, 3);
  assert.equal(timeline[2].active, 1);
  assert.equal(app.top.render().draft.text, '');
  app.top.render().actions.onOpenProfile();
  assert.equal(typeof app.top.render().actions.onOpenAuth, 'function');
  app.destroy();
  assert.equal(listeners.size, 0);
});

test('退出后旧页面的跳转不影响游客栈，根弹窗仍能重试凭据清理', () => {
  const { app, exitStore, timeline } = createSessionApp(true);
  app.publish({ isSessionReady: true, sessionKey: 'signed-in' });
  const openOldProfile = app.top.render().actions.onOpenProfile;
  const signingOut = { signingOut: true, failed: false, canDismiss: false };
  exitStore.publish({ signOutDialog: signingOut });
  assert.equal(app.dialogs.signOut, signingOut);

  app.publish(guest);
  const guestHome = app.top;
  assert.equal(timeline[0].closed, true);
  openOldProfile();
  assert.equal(app.top, guestHome);
  assert.equal(app.dialogs.signOut, signingOut);
  assert.equal(exitStore.active, 1);

  const failed = { signingOut: false, failed: true, canDismiss: true };
  exitStore.publish({ signOutDialog: failed });
  assert.equal(app.dialogs.signOut, failed);
  exitStore.confirmSignOut = () => exitStore.publish({});
  app.dialogs.onConfirmSignOut();
  assert.equal(app.dialogs.signOut, null);
  assert.equal(app.top, guestHome);
  app.destroy();
  assert.equal(exitStore.closed, true);
});

test('仅账号栈开放个人信息，独立编辑且不订阅统计，出栈后恢复身份与时间线草稿', () => {
  const sessionApp = createSessionApp(true);
  const { app, profile } = sessionApp;
  app.publish(guest);
  app.top.render().actions.onOpenProfile();
  assert.equal(app.top.render().actions.onOpenProfileInfo, undefined);
  app.publish({ isSessionReady: true, sessionKey: 'user' });
  let identity = { signedIn: true, email: 'xiaoman@example.com', nicknameSummary: '未设置', timelineTitle: '懒人笔记' };
  const subscribe = kn.observeProfile;
  const calls = [];
  kn.observeProfile = (store, receive) => {
    const subscription = subscribe(store, receive);
    const publish = draft => receive({ identity, nicknameDraft: draft, canEditProfile: true,
      syncStatus: { name: 'Idle' }, canSaveNickname: draft != null });
    store.openNicknameEditor = () => publish('');
    store.updateNicknameDraft = value => publish(value);
    store.dismissNicknameEditor = () => publish(null);
    store.saveNickname = () => calls.push('save');
    publish(null);
    return subscription;
  };
  const home = app.top;
  home.render().actions.onUpdateDraft('保留输入');
  home.render().actions.onOpenProfile();
  const root = app.top;
  root.render().actions.onOpenProfileInfo();
  const page = app.top;
  assert.equal(profile[1].observeStats, true);
  assert.equal(profile[1].active, 0);
  assert.equal(profile[2].observeStats, false);
  assert.equal(profile[2].observeExitDialogs, false);
  assert.equal(page.render().email, identity.email);
  assert.equal(page.render().nicknameSummary, '未设置');
  const actions = page.render().actions;
  actions.onOpenNicknameEditor();
  assert.equal(page.render().nicknameDraft, '');
  actions.onUpdateNicknameDraft('不保存');
  actions.onDismissNicknameEditor();
  assert.equal(page.render().nicknameDraft, null);
  actions.onOpenNicknameEditor();
  actions.onUpdateNicknameDraft('小满');
  assert.equal(page.render().nicknameDraft, '小满');
  actions.onSaveNickname();
  identity = { ...identity, nicknameSummary: '小满', timelineTitle: '小满', avatarPath: '/picked.jpg' };
  actions.onBack();
  assert.equal(profile[2].closed, true);
  assert.deepEqual(calls, ['save']);
  assert.equal(app.top, root);
  assert.equal(root.render().identity, identity);
  root.render().actions.onBack();
  sessionApp.identityObserver()(identity);
  assert.equal(home.render().title, '小满');
  assert.equal(home.render().avatarPath, '/picked.jpg');
  assert.equal(home.render().draft.text, '保留输入');
  app.destroy();
  assert.equal(sessionApp.identityObserver(), undefined);
});

test('注册昵称、超限提示和预选头像来自共享表单，选图中禁止提交，表单锁定时拒收头像', () => {
  const calls = [];
  let publish;
  const current = {
    mode: { name: 'Register' }, nickname: '小满', nicknameTooLong: false, inputsEnabled: true,
    avatarPath: '/cache/a.jpg', canSubmit: true
  };
  let snapshot = current;
  kn.createAuthStore = () => ({
    get snapshot() { return snapshot; },
    updateNickname: name => calls.push(['nickname', name]),
    replaceAvatar: path => calls.push(['avatar', path]),
    clearAvatar: () => calls.push('clear'),
    submit: () => calls.push('submit'),
    close: () => calls.push('close')
  });
  kn.observeAuth = (_, receive) => {
    publish = receive;
    receive(current);
    return { cancel() {} };
  };
  const picker = { picking: false, failed: false, cancel: () => calls.push('cancelPicker') };
  const page = mount(AuthRoute, undefined, { picker });
  page.show();
  const form = page.render();
  assert.equal(form.nickname, '小满');
  assert.equal(form.avatarPath, '/cache/a.jpg');
  form.actions.onUpdateNickname('小满夏');
  publish({ ...current, nicknameTooLong: true, canSubmit: false });
  assert.equal(page.render().nicknameTooLong, true);
  assert.equal(page.render().canSubmit, false);
  publish(current);
  let accept;
  picker.pick = (_, callback) => {
    picker.picking = true;
    accept = callback;
  };
  form.actions.onPickAvatar();
  assert.equal(page.render().canSubmit, false);
  form.actions.onSubmit();
  // 选图期间表单已锁定，页面尚未收到新的订阅快照。
  snapshot = { ...current, inputsEnabled: false };
  assert.equal(accept('/cache/locked.jpg'), false);
  snapshot = current;
  assert.equal(accept('/cache/b.jpg'), true);
  picker.picking = false;
  picker.failed = true;
  form.actions.onClearAvatar();
  assert.equal(page.render().avatarPickFailed, false);
  form.actions.onPickAvatar();
  page.destroy();
  assert.deepEqual(calls, [['nickname', '小满夏'], ['avatar', '/cache/b.jpg'], 'clear', 'cancelPicker', 'close']);
});

for (const [Route, name, snapshot] of [
  [AuthRoute, '注册页', { ...INITIAL_AUTH, mode: { name: 'Register' } }],
  [ProfileInfoRoute, '个人信息页', { ...INITIAL_PROFILE, identity: { signedIn: true }, canEditProfile: true }]
]) {
  test(name + '销毁时取消正在编码的头像，不向已关闭的会话移交文件', async () => {
    const paths = [];
    const store = { snapshot, replaceAvatar: path => paths.push(path), close() {} };
    kn.createAuthStore = kn.createProfileStore = () => store;
    kn.observeAuth = kn.observeProfile = () => ({ cancel() {} });
    const started = Promise.withResolvers();
    const done = Promise.withResolvers();
    const { picker, events } = avatarPickerFixture({
      pack() {
        started.resolve();
        return done.promise;
      }
    });
    // 路由不等待系统选图，测试保留任务以便在销毁后检查文件归属。
    let pending;
    const pick = picker.pick.bind(picker);
    picker.pick = (...args) => { pending = pick(...args); };
    const page = mount(Route, pickerContext, { picker });
    page.show();
    page.render().actions.onPickAvatar();
    await started.promise;
    page.destroy();
    done.resolve();
    await pending;
    assert.deepEqual(paths, []);
    assert.deepEqual(events.at(-1), ['unlink', '/cache/avatars/avatar_1.jpg']);
    assert.equal(picker.failed, false);
  });
}

test('设置与安全页从各自的资料快照读取账号权限，不订阅笔记统计', () => {
  const { app, profile, exitStore } = createSessionApp(true);
  app.publish({ isSessionReady: true, sessionKey: 'active' });
  app.top.render().actions.onOpenProfile();
  app.top.render().actions.onOpenSettings();
  const settings = app.top;
  assert.equal(profile[1].observeStats, false);
  assert.equal(profile[1].observeExitDialogs, true);
  assert.equal(settings.render().signedIn, true);
  profile[1].publish({ identity: { signedIn: false } });
  assert.equal(settings.render().signedIn, false);
  profile[1].publish({});
  const confirm = { signingOut: false, failed: false, canDismiss: true };
  profile[1].requestSignOut = () => exitStore.publish({ signOutDialog: confirm });
  exitStore.dismissSignOutDialog = () => exitStore.publish({});
  settings.render().onRequestSignOut();
  assert.equal(app.dialogs.signOut, confirm);
  app.dialogs.onDismiss();
  assert.equal(app.dialogs.signOut, null);

  settings.render().onOpenAccountSecurity();
  const security = app.top;
  assert.equal(profile[1].active, 0);
  assert.equal(profile[2].observeStats, false);
  assert.equal(profile[2].observeExitDialogs, true);
  const identity = { signedIn: true, email: 'xiaoman@example.com' };
  profile[2].publish({ identity, canEditProfile: true });
  assert.equal(security.render().email, identity.email);
  assert.equal(security.render().active, true);
  profile[2].publish({ identity, canEditProfile: false, deleteAccountDialog: {} });
  assert.equal(security.render().deletionVisible, true);
  assert.equal(security.render().active, false);
  profile[2].publish({ identity, canEditProfile: false, deletionPostponed: true });
  assert.equal(security.render().deletionVisible, false);
  assert.equal(security.render().active, false);
  assert.equal(security.render().deletionPostponed, true);
  security.render().onBack();
  assert.equal(profile[2].closed, true);
  assert.equal(app.top, settings);
  assert.equal(profile[1].active, 1);
  app.destroy();
});

test('账号安全页仅在改密弹窗打开期间持有表单，隐藏后恢复，关闭后忽略迟到输入', () => {
  createFixture();
  const forms = trackSessions();
  const calls = [];
  const accountStore = {
    createChangePassword: () => Object.assign(forms.create(), {
      sendCode: () => calls.push('send'),
      submit: (...values) => calls.push(values)
    })
  };
  kn.observeChangePassword = (store, receive) => {
    receive({ sent: true, busy: false });
    return forms.observe(store);
  };
  const page = mount(AccountSecurityRoute, undefined, { container: new AppContainer(accountStore) });
  page.show();
  assert.equal(page.render().passwordState, null);
  page.render().onOpenChangePassword();
  page.render().onOpenChangePassword();
  const [form] = forms.sessions;
  assert.equal(form.active, 1);
  page.render().onSendCode();
  page.hide();
  assert.equal(form.active, 0);
  assert.equal(form.closed, false);
  page.show();
  assert.equal(forms.sessions.length, 1);
  assert.equal(form.active, 1);
  const { onSubmit, onDismissChangePassword } = page.render();
  const input = [' old password ', ' NewExample123 ', ' NewExample123 ', '001234'];
  onSubmit(...input);
  onDismissChangePassword();
  assert.equal(form.closed, true);
  assert.equal(page.render().passwordState, null);
  onSubmit(...input);
  assert.deepEqual(calls, ['send', input]);
  page.render().onOpenChangePassword();
  page.destroy();
  assert.equal(forms.sessions[1].closed, true);
});

test('根页面订阅游客合并弹窗并透传确认与取消操作，A05 切号后释放 A 全部页面并重建独立 B 栈', () => {
  const sessionApp = createSessionApp(true);
  const { app, timeline, tags, accountStore } = sessionApp;
  const search = trackSessions(INITIAL_SEARCH);
  const mergeActions = [];
  kn.createSearchStore = () => search.create();
  kn.observeSearch = (store, receive) => {
    receive({
      keyword: '', dates: { period: { name: 'All' } }, availableTags: [], selectedIds: [],
      results: [], viewState: { name: 'Empty' },
      sharesResultsWith: () => true, sharesTagsWith: () => true, sharesSelectionWith: () => true
    });
    return search.observe(store);
  };
  accountStore.confirmGuestMerge = () => mergeActions.push('confirm');
  accountStore.dismissGuestMerge = () => mergeActions.push('dismiss');

  // 账号 A 打开时间线（带头像与草稿）、标签管理与搜索页。
  app.publish({ isSessionReady: true, sessionKey: 'account-a' });
  const homeA = app.top;
  sessionApp.identityObserver()({
    signedIn: true, email: 'a@example.com', timelineTitle: '账号A', avatarPath: '/cache/a.jpg'
  });
  homeA.render().actions.onUpdateDraft('账号A未发草稿');
  assert.equal(homeA.render().avatarPath, '/cache/a.jpg');
  const staleOpenSearchFromA = homeA.render().actions.onOpenSearch;
  homeA.render().actions.onOpenProfile();
  app.top.render().actions.onOpenTagManagement();
  app.top.render().actions.onSelectTag('tag-a');
  assert.equal(tags.length, 1);
  assert.equal(search.sessions.length, 1);
  assert.equal(search.sessions[0].active, 1);

  // 退出账号 A 回到游客，再登录账号 B 并弹出游客合并弹窗。
  app.publish(guest);
  assert.equal(timeline[0].closed, true);
  assert.equal(tags[0].closed, true);
  assert.equal(search.sessions[0].closed, true);

  app.publish({ isSessionReady: true, sessionKey: 'account-b' });
  const homeB = app.top;
  assert.equal(homeB.render().draft.text, '');
  assert.equal(homeB.render().avatarPath, undefined);
  assert.equal(homeB.render().title, '懒人笔记');
  // 账号 A 的迟到路由回调不会影响账号 B 的页面栈。
  staleOpenSearchFromA();
  assert.equal(app.top, homeB);

  const prompt = {
    email: 'b@example.com', noteCount: 20, merging: false, failed: false,
    needsCorrection: false, canConfirm: true, canDismiss: true
  };
  app.publishMergeDialog(prompt);
  assert.equal(app.mergeDialog.dialog, prompt);
  app.mergeDialog.onDismiss();
  app.mergeDialog.onConfirm();
  assert.deepEqual(mergeActions, ['dismiss', 'confirm']);
  app.publishMergeDialog(null);
  assert.equal(app.mergeDialog.dialog, null);

  // 账号 B 打开新的搜索与标签管理，与账号 A 会话完全独立。
  homeB.render().actions.onOpenSearch();
  assert.equal(search.sessions.length, 2);
  assert.equal(search.sessions[1].active, 1);
  app.destroy();
  assert.equal(search.sessions[1].closed, true);
});

import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { registerHooks, stripTypeScriptTypes } from 'node:module';
import { runInNewContext } from 'node:vm';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

// Node 不渲染 ArkUI。替换目的页的内容区和系统 API，保留 Route 的修饰器链、销毁逻辑和时区监听。
async function loadRoutes() {
  const kits = 'data:text/javascript,export const KeyboardAvoidMode = { OFFSET: "offset", RESIZE: "resize" }, commonEventManager = {}, BusinessError = null, hilog = {warn(){},error(){}}';
  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      if (specifier === '@kit.ArkUI' || specifier === '@kit.BasicServicesKit' || specifier === '@kit.PerformanceAnalysisKit') {
        return { url: kits, shortCircuit: true };
      }
      return nextResolve(specifier, context);
    },
    load(url, context, nextLoad) {
      const result = nextLoad(url, context);
      if (!url.endsWith('Route.ets')) return result;
      const source = result.source
        .replace(/@ComponentV2\s+export\s+struct\b/, 'export class')
        .replace(/@(?:Event|Local|Param|Builder)\b/g, '')
        .replace(/^import\s*\{\s*(?:\w+Screen|NoteTagEditor)\s*\}\s*from .*$/gm, '')
        .replace(/\b(?:Timeline|Profile|Search|TagManagement)Screen\(/g, 'this.onRenderScreen?.(')
        .replace(/NoteTagEditor\(/g, 'this.onRenderSheet?.(')
        // 以同级的右括号为边界，执行向 Screen 传参的求值并替换为 destination 桩对象。
        .replace(/^([ \t]*)NavDestination\(\)\s*\{([\s\S]*?)^\1\}/m, '$1{$2}\n$1this.destination');
      return { ...result, source };
    }
  });
  try {
    const { commonEventManager } = await import(kits);
    const { kn, TimelineRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/timeline/TimelineRoute');
    const { ProfileRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/profile/ProfileRoute');
    const { SearchRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/search/SearchRoute');
    const { TagManagementRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/tags/TagManagementRoute');
    return { kn, TimelineRoute, ProfileRoute, SearchRoute, TagManagementRoute, commonEventManager };
  } finally {
    hook.deregister();
  }
}

const { kn, TimelineRoute, ProfileRoute, SearchRoute, TagManagementRoute, commonEventManager } = await loadRoutes();
const { SelectedNoteResult } = await import('../entry/src/main/ets/feature/search/SelectedNoteResult.ts');
const { AppDestination } = await import('../entry/src/main/ets/pages/AppDestination.ts');
globalThis.SheetSize = { FIT_CONTENT: 2 };
globalThis.SheetKeyboardAvoidMode = { NONE: 0, TRANSLATE_AND_SCROLL: 3 };
globalThis.$r = key => key;

function mount(Route, context, params = {}) {
  const route = Object.assign(new Route(), params);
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
    onShown(callback) { this.show = callback; return this; },
    onHidden(callback) { this.hide = callback; return this; },
    destroy() { route.aboutToDisappear(); }
  };
  route.destination = events;
  route.onRenderSheet = props => { events.sheet = props; };
  route.build();
  assert.equal(events.titleBarHidden, true, Route.name + ' 使用自定义顶栏时应隐藏系统标题栏');
  assert.equal(typeof events.show, 'function', Route.name + ' 未绑定 onShown');
  assert.equal(typeof events.hide, 'function', Route.name + ' 未绑定 onHidden');
  return events;
}

// 在原生边界分别跟踪会话与订阅，避免隐藏时误关闭会话也通过检查。
function trackSessions() {
  const sessions = [];
  function create(...args) {
    assert.deepEqual(args, [], '页面创建会话时不应传入持久目录');
    const store = {
      active: 0, closed: false,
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

function createFixture() {
  const listeners = new Set();
  Object.assign(commonEventManager, {
    Support: { COMMON_EVENT_TIMEZONE_CHANGED: 'timezone' },
    createSubscriberSync: () => ({}),
    subscribe: subscriber => listeners.add(subscriber),
    unsubscribe: subscriber => listeners.delete(subscriber)
  });
  const timeline = trackSessions();
  const profile = trackSessions();
  const tags = trackSessions();
  kn.createTimelineStore = (replaceDraft, ...args) => {
    assert.equal(typeof replaceDraft, 'function');
    return timeline.create(...args);
  };
  kn.observeTimeline = timeline.observe;
  kn.createProfileStore = profile.create;
  kn.observeProfileStats = profile.observe;
  kn.createTagManagementStore = tags.create;
  kn.observeTagManagement = tags.observe;
  return { timeline: timeline.sessions, profile: profile.sessions, tags: tags.sessions, listeners };
}

test('首页在打开个人主页或搜索前清除输入焦点', () => {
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
});

test('时间线往返个人主页，只有可见页面订阅，出栈释放会话', () => {
  const { timeline, profile, listeners } = createFixture();
  const home = mount(TimelineRoute);
  assert.equal(timeline.length, 0);
  home.show();
  const [store] = timeline;
  assert.equal(store.active, 1);
  for (let visit = 0; visit < 2; visit++) {
    home.hide();
    assert.equal(store.active, 0, '离开时间线应退订');
    assert.equal(listeners.size, 0, '离开时间线应停止时区监听');
    assert.equal(store.closed, false);
    const page = mount(ProfileRoute);
    assert.equal(profile.length, visit);
    page.show();
    page.show();
    const guest = profile[visit];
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
  assert.equal(tags.length, 0);
  page.show();
  page.show();
  const [store] = tags;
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

  const route = new TagManagementRoute();
  route.onBack = () => calls.push('back');
  let screenProps;
  route.onRenderScreen = props => { screenProps = props; };
  route.destination = {
    hideTitleBar() { return this; },
    onShown(fn) { this.show = fn; return this; },
    onHidden(fn) { this.hide = fn; return this; }
  };
  route.build();
  route.destination.show();

  const tag = { id: 'tag-1', name: '工作', count: 3 };
  receive({
    tags: [tag],
    viewState: { name: 'Success' },
    showReadErrorBanner: true,
    loading: false,
    readFailed: true,
    writing: false,
    canConfirm: false,
    error: { name: 'NameConflict' },
    dialog: { kind: { name: 'Rename' }, tag, renameInput: '灵感' }
  });
  route.build();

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
  route.aboutToDisappear();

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

test('搜索页隐藏后复用会话，出栈先退订再关闭', () => {
  const search = trackSessions();
  const { listeners } = createFixture();
  kn.createSearchStore = id => {
    assert.equal(id, null);
    return search.create();
  };
  kn.observeSearch = search.observe;
  const page = mount(SearchRoute);
  assert.equal(search.sessions.length, 0);
  page.show();
  page.show();
  const [store] = search.sessions;
  assert.equal(listeners.size, 1);
  assert.equal(store.active, 1);
  page.hide();
  assert.equal(store.active, 0);
  assert.equal(store.closed, false);
  page.show();
  assert.equal(store.active, 1);
  assert.equal(search.sessions.length, 1);
  assert.equal(listeners.size, 1);
  page.destroy();
  assert.equal(listeners.size, 0);
  assert.equal(store.closed, true);
});

test('刷新沿用共享结果状态，已有结果时提示重试，首次失败展示失败页', () => {
  let publish;
  const calls = [];
  kn.createSearchStore = () => ({
    updateKeyword: text => calls.push(text),
    retryRead: () => calls.push('retry'),
    reset: () => calls.push('reset'),
    close() {}
  });
  const results = [{ id: '2' }, { id: '1' }];
  const filters = { dates: { period: { name: 'All' } }, availableTags: [], sharesTagsWith: () => true, sharesSelectionWith: () => true };
  const initial = { keyword: '', results, selectedIds: [], viewState: { name: 'Success' } };
  kn.observeSearch = (_, observer) => {
    publish = state => observer(Object.assign(state, filters));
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
});

test('标签预选仅在创建时传入，日期按公历分量提交，切换时区和恢复均刷新', () => {
  const { listeners } = createFixture();
  const calls = [];
  let notify;
  let publish;
  commonEventManager.subscribe = (subscriber, callback) => {
    listeners.add(subscriber);
    notify = callback;
  };
  kn.SearchPeriod = { Custom: { name: 'Custom' }, Today: { name: 'Today' } };
  kn.searchDay = (year, month, day) => ({ year, month, day });
  kn.createSearchStore = id => {
    calls.push(id);
    return {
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
    sharesResultsWith: () => true, sharesTagsWith: () => true, sharesSelectionWith: () => true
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
  publish({ ...initial, invalidDates: true, get availableTags() { assert.fail('重复读取候选标签'); } });
  assert.equal(page.render().period, 'Custom');
  assert.equal(page.screenProps.availableTags, availableTags);
  publish({ ...initial, selectedIds: ['idea'], sharesSelectionWith: () => false });
  assert.deepEqual(page.render().selectedIds, ['idea']);
  screen.onUpdateDateFilter('Custom', start, end);
  notify();
  page.hide();
  assert.equal(listeners.size, 0);
  notify();
  page.show();
  page.destroy();
  assert.deepEqual(calls, ['work', 'idea', 'untagged', [kn.SearchPeriod.Custom, start, null],
    [kn.SearchPeriod.Custom, start, end], 'refresh', 'refresh']);
});

// 执行 Index 的实际分发回调，导航栈只存在于容器侧。
function searchRouteProps(paths) {
  const index = readFileSync(new URL('../entry/src/main/ets/pages/Index.ets', import.meta.url), 'utf8');
  const destination = index.slice(index.indexOf('  destination('), index.indexOf('  build()'));
  let props;
  const page = runInNewContext(stripTypeScriptTypes('new class { ' + destination + ' }'), {
    AppDestination, SearchRoute: params => { props = params; }
  });
  page.paths = paths;
  page.destination(AppDestination.Search, null);
  return props;
}

test('仅当前查询成功时可选择，旧结果的迟到点击被忽略', () => {
  createFixture();
  const selected = [];
  let publish;
  kn.createSearchStore = () => ({ close() {} });
  kn.observeSearch = (_, observer) => {
    publish = (canSelectResult, readFailed = false) => observer({
      viewState: { name: 'Success' }, dates: { period: { name: 'All' } },
      canSelectResult, readFailed, results: [{ id: 'note' }], availableTags: [], selectedIds: [],
      sharesResultsWith: () => true, sharesTagsWith: () => true, sharesSelectionWith: () => true
    });
    return { cancel() {} };
  };
  const pathStack = {
    popToName: (name, result) => selected.push({ name, result }),
    pop: () => selected.push('back')
  };
  const props = searchRouteProps(pathStack);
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
});

test('首页恢复前先提交定位，重复选择同一 ID 仍生效，普通返回保留草稿', () => {
  createFixture();
  const events = [];
  const home = mount(TimelineRoute);
  kn.createTimelineStore = () => ({
    locateNote: id => events.push(id), refreshTime() {}, close() {}
  });
  let publish;
  kn.observeTimeline = (_, observer) => {
    events.push('observe');
    publish = observer;
    return { cancel() {} };
  };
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
  assert.deepEqual(events, ['observe', 'target', 'observe', 'observe', 'target', 'observe']);
  // 其他页面回传同名字段时不能误触发定位。已恢复订阅后收到有效结果也能直接处理。
  home.result({ noteId: 'other' });
  home.result(undefined);
  assert.equal(events.length, 6);
  home.result(new SelectedNoteResult('target'));
  assert.equal(events.length, 7);
  assert.equal(events.at(-1), 'target');
  const state = {
    editingId: null, viewState: { name: 'Success' }, rows: [{ id: 'target' }],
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

import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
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
        .replace(/@(?:Event|Local|Builder)\b/g, '')
        .replace(/^import\s*\{\s*(?:\w+Screen|NoteTagEditor)\s*\}\s*from .*$/gm, '')
        .replace(/\b(?:Timeline|Profile|TagManagement)Screen\(/g, 'this.onRenderScreen?.(')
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
    const { TagManagementRoute } = await loadWithNativeStub('../entry/src/main/ets/feature/tags/TagManagementRoute');
    return { kn, TimelineRoute, ProfileRoute, TagManagementRoute, commonEventManager };
  } finally {
    hook.deregister();
  }
}

const { kn, TimelineRoute, ProfileRoute, TagManagementRoute, commonEventManager } = await loadRoutes();
globalThis.SheetSize = { FIT_CONTENT: 2 };
globalThis.SheetKeyboardAvoidMode = { NONE: 0, TRANSLATE_AND_SCROLL: 3 };
globalThis.$r = key => key;

function mount(Route, context) {
  const route = new Route();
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

test('首页在请求打开个人主页前清除输入焦点', () => {
  const home = new TimelineRoute();
  const calls = [];
  home.getUIContext = () => ({
    getFocusController: () => ({ clearFocus: () => calls.push('clearFocus') })
  });
  home.onOpenProfile = () => calls.push('openProfile');

  home.actions.onOpenProfile();
  assert.deepEqual(calls, ['clearFocus', 'openProfile']);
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

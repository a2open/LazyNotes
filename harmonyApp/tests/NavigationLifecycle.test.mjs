import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

// Node 不渲染 ArkUI。替换目的页的内容区和系统 API，保留 Route 的修饰器链、销毁逻辑和时区监听。
async function loadRoutes() {
  const kits = 'data:text/javascript,export const commonEventManager = {}, BusinessError = null, hilog = {}';
  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      if (specifier === '@kit.BasicServicesKit' || specifier === '@kit.PerformanceAnalysisKit') {
        return { url: kits, shortCircuit: true };
      }
      return nextResolve(specifier, context);
    },
    load(url, context, nextLoad) {
      const result = nextLoad(url, context);
      if (!url.endsWith('Route.ets')) return result;
      const source = result.source
        .replace(/@ComponentV2\s+export\s+struct\b/, 'export class')
        .replace(/@Event\b/g, '')
        .replace(/^import\s*\{\s*\w+Screen\s*\}\s*from .*$/gm, '')
        // 以同级的右括号为边界，避免匹配到内容区内嵌组件的修饰器。
        .replace(/^([ \t]*)NavDestination\(\)\s*\{[\s\S]*?^\1\}/m, '$1this.destination');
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

function mount(Route) {
  const route = new Route();
  const events = {
    hideTitleBar(hidden) { this.titleBarHidden = hidden; return this; },
    onShown(callback) { this.show = callback; return this; },
    onHidden(callback) { this.hide = callback; return this; },
    destroy() { route.aboutToDisappear(); }
  };
  route.destination = events;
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

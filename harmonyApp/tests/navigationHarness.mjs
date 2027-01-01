import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { runInNewContext } from 'node:vm';
import { AppDestination } from '../entry/src/main/ets/pages/AppDestination.ts';

// 只转换 ArkUI 声明和容器语法，保留 Index 的就绪判断、ForEach 键和 Host 的路由分发。
const source = readFileSync(new URL('../entry/src/main/ets/pages/Index.ets', import.meta.url), 'utf8')
  .replace(/^import .*$/gm, '')
  .replace(/@(?:Entry|ComponentV2|Local|Param|Builder)\b/g, '')
  .replace('struct SessionNavigationHost', 'class Host')
  .replace('struct Index', 'class Index')
  .replace(/Navigation\(this.paths\)\s*\{\s*\}/, 'Navigation(this.paths)')
  .replace(/^([ \t]*)Stack\(\)\s*\{([\s\S]*?)^\1\}/m, '$1Stack(() => {$2})');
const script = stripTypeScriptTypes(source + '\n({ Index, Host })');

/** 单独执行某个目的页的分发，供搜索结果和不可达路由测试使用。 */
export function navigationHost(paths, routes) {
  const { Host } = runInNewContext(script, { AppDestination, NavPathStack, ...routes });
  return Object.assign(new Host(), { paths });
}

// ArkUI 在 Host 首次构建前允许压入首页，绑定目的页构造器后再显示。
class NavPathStack {
  pages = [];
  pending = [];

  pushPath(path) {
    if (!this.destination) {
      this.pending.push(path);
      return;
    }
    this.top?.hide();
    this.destination(path.name, path.param);
    this.top.show();
  }

  get top() { return this.pages.at(-1); }

  pop() {
    this.top.hide();
    this.pages.pop().destroy();
    this.top.show();
  }

  destroy() {
    while (this.pages.length) this.pages.pop().destroy();
  }
}

/** 模拟单个带键的导航容器。页面的显示、隐藏和销毁均执行真实 Route 回调。 */
export function mountIndex(kn, mount, routes) {
  let host;
  let mountedKey;
  let observer;
  const context = { setKeyboardAvoidMode() {}, getFocusController: () => ({ clearFocus() {} }) };
  const { Index, Host } = runInNewContext(script, {
    kn, AppDestination, NavPathStack, KeyboardAvoidMode: {}, LaunchMode: {}, NavigationMode: {},
    $r: key => key,
    Stack(content) {
      content();
      return { width() { return this; }, height() { return this; }, backgroundColor() {} };
    },
    ForEach(items, build, keyOf) {
      assert.equal(items.length, 1);
      const key = keyOf(items[0]);
      if (host && key === mountedKey) return;
      host?.paths.destroy();
      mountedKey = key;
      build(items[0]);
    },
    SessionNavigationHost(props) {
      host = Object.assign(new Host(), props);
      host.aboutToAppear();
      host.build();
    },
    Navigation(paths) {
      return {
        mode() { return this; },
        hideNavBar() { return this; },
        navDestination(builder) {
          paths.destination = builder.bind(host);
          for (const path of paths.pending.splice(0)) paths.pushPath(path);
        }
      };
    },
    ...Object.fromEntries(Object.entries(routes).map(([name, Route]) => [
      name, props => host.paths.pages.push(mount(Route, context, props))
    ]))
  });
  kn.observeSessionNavigation = receive => {
    assert.equal(observer, undefined);
    observer = receive;
    return { cancel() { observer = undefined; } };
  };
  const root = new Index();
  root.getUIContext = () => context;
  root.aboutToAppear();
  root.build();
  return {
    get top() { return host?.paths.top; },
    publish(session) {
      observer(session);
      root.build();
    },
    destroy() {
      root.aboutToDisappear();
      assert.equal(observer, undefined, '根页面销毁时应取消会话订阅');
      host?.paths.destroy();
    }
  };
}

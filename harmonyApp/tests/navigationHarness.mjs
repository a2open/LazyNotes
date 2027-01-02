import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { runInNewContext } from 'node:vm';
import { loadWithNativeStub } from './arktsLoader.mjs';
import { AppDestination } from '../entry/src/main/ets/navigation/AppDestination.ts';

const { AppContainer } = await loadWithNativeStub('../entry/src/main/ets/core/state/AppContainer');
const { IndexViewModel } = await loadWithNativeStub('../entry/src/main/ets/pages/IndexViewModel');
const { ProfileViewModel } = await loadWithNativeStub('../entry/src/main/ets/feature/profile/ProfileViewModel');

const navigatorSource = readFileSync(
  new URL('../entry/src/main/ets/navigation/AppNavigator.ets', import.meta.url),
  'utf8'
)
  .replace(/^import .*$/gm, '')
  .replace(/^export\s+/gm, '');
const navigatorScript = stripTypeScriptTypes(navigatorSource + '\nAppNavigator');

// 只转换 ArkUI 声明和容器语法，保留真实的 wrapBuilder 路由表与 AppNavigation 生命周期。
const navigationSource = readFileSync(
  new URL('../entry/src/main/ets/navigation/AppNavigation.ets', import.meta.url),
  'utf8'
)
  .replace(/^import .*$/gm, '')
  .replace(/@(?:ComponentV2|Builder|Param|Event)\b/g, '')
  .replace(/@Monitor\('sessionKey'\)/, '')
  .replace('export struct AppNavigation', 'class AppNavigation')
  .replace(/(Navigation\([^)]+\))\s*\{\s*\}/, '$1');
const navigationScript = stripTypeScriptTypes(navigationSource + '\nAppNavigation');

const indexSource = readFileSync(
  new URL('../entry/src/main/ets/pages/Index.ets', import.meta.url),
  'utf8'
)
  .replace(/^import .*$/gm, '')
  .replace(/@(?:Entry|ComponentV2)\b/g, '')
  .replace('struct Index', 'class Index')
  .replace(/^([ \t]*)Stack\(\)\s*\{([\s\S]*?)^\1\}/m, '$1Stack(() => {$2})');
const indexScript = stripTypeScriptTypes(indexSource + '\nIndex');

/** 在 Node 环境创建真实 AppNavigator 类，允许注入自定义 NavPathStack。 */
export function createAppNavigatorClass(CustomNavPathStack = NavPathStack) {
  return runInNewContext(navigatorScript, {
    AppDestination,
    NavPathStack: CustomNavPathStack,
    LaunchMode: { MOVE_TO_TOP_SINGLETON: 1 }
  });
}

/** 创建真实 AppNavigation 组件类，允许测试替换各目的页组件与底层 NavPathStack。 */
export function createAppNavigation(components, CustomNavPathStack = NavPathStack) {
  const AppNavigator = createAppNavigatorClass(CustomNavPathStack);
  const AppNavigation = runInNewContext(navigationScript, {
    AppContainer,
    AppDestination,
    AppNavigator,
    NavigationMode: { Stack: 0 },
    wrapBuilder: builder => ({ builder }),
    ...components
  });
  return new AppNavigation();
}

/** 创建真实 Index 组件实例，保留会话模型、退出弹窗模型订阅与根布局分发。 */
export function createIndex(components, accountStore = null) {
  const container = accountStore instanceof AppContainer ? accountStore : new AppContainer(accountStore);
  const Index = runInNewContext(indexScript, {
    AppContainer,
    IndexViewModel,
    ProfileViewModel,
    getAppContainer: () => container,
    ...components
  });
  return new Index();
}

// 模拟 ArkUI NavPathStack：在 Navigation 绑定 navDestination 后回放挂起入栈，并跟踪页面显示/隐藏/销毁。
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

  popToName(name, result) {
    const index = this.pages.findIndex(page => page.routeName === name);
    assert.ok(index >= 0, '未找到目标路由 ' + name);
    while (this.pages.length - 1 > index) {
      this.top.hide();
      this.pages.pop().destroy();
    }
    this.top.result?.(result);
    this.top.show();
  }

  clear() {
    this.pending.length = 0;
    if (this.pages.length > 0) {
      this.top?.hide();
      while (this.pages.length) {
        this.pages.pop().destroy();
      }
    }
  }
}

/** 模拟完整根页面与唯一导航容器。页面的显示、隐藏和销毁均执行真实 Route 回调。 */
export function mountIndex(kn, mount, routes, accountStore = null) {
  let navInstance = null;
  let navigationMountCount = 0;
  let exitDialogs;
  let mergeDialogProps;
  let observer;
  let mergeObserver;
  kn.observeSessionNavigation = (account, receive) => {
    assert.equal(account, accountStore);
    assert.equal(observer, undefined);
    observer = receive;
    return { cancel() { observer = undefined; } };
  };
  kn.observeGuestMergeDialog = (account, receive) => {
    assert.equal(account, accountStore);
    assert.equal(mergeObserver, undefined);
    mergeObserver = receive;
    return { cancel() { mergeObserver = undefined; } };
  };
  const context = { getFocusController: () => ({ clearFocus() {} }) };

  const routeConstructors = Object.fromEntries(Object.entries(routes).map(([name, Route]) => [
    name, props => {
      const mounted = mount(Route, context, props);
      mounted.routeName = name === 'TimelineRoute' ? AppDestination.Timeline : name;
      navInstance.navigator.paths.pages.push(mounted);
    }
  ]));

  const AppNavigation = runInNewContext(navigationScript, {
    AppContainer,
    AppDestination,
    AppNavigator: createAppNavigatorClass(NavPathStack),
    NavigationMode: { Stack: 0 },
    wrapBuilder: builder => ({ builder }),
    Navigation(paths) {
      return {
        mode() { return this; },
        hideNavBar() { return this; },
        navDestination(builder) {
          if (!paths.destination) {
            navigationMountCount++;
          }
          paths.destination = builder.bind(navInstance);
          for (const path of paths.pending.splice(0)) paths.pushPath(path);
        }
      };
    },
    ...routeConstructors
  });

  function unmountNavigation() {
    if (!navInstance) return;
    navInstance.aboutToDisappear();
    navInstance = null;
  }

  const container = accountStore instanceof AppContainer ? accountStore : new AppContainer(accountStore);
  const root = createIndex({
    AppNavigation(props) {
      if (!navInstance) {
        navInstance = new AppNavigation();
        navInstance.sessionKey = props.sessionKey;
        navInstance.container = props.container;
        navInstance.canOpenAuth = props.canOpenAuth;
        navInstance.aboutToAppear();
        navInstance.build();
        return;
      }
      const previousKey = navInstance.sessionKey;
      navInstance.sessionKey = props.sessionKey;
      navInstance.container = props.container;
      navInstance.canOpenAuth = props.canOpenAuth;
      // Node 不执行 ArkUI 的 @Monitor，按 @Param 值变化触发会话监听。
      if (previousKey !== navInstance.sessionKey) {
        navInstance.onSessionKeyChanged();
      }
      navInstance.build();
    },
    AccountExitDialogs(props) {
      exitDialogs = props;
    },
    GuestMergeDialog(props) {
      mergeDialogProps = props;
    },
    $r: key => key,
    Stack(content) {
      const hadSession = root.model.session !== null;
      if (!hadSession) {
        unmountNavigation();
      }
      content();
      return { width() { return this; }, height() { return this; }, backgroundColor() {} };
    }
  }, container);

  assert.equal(observer, undefined, '根模型仅应在 aboutToAppear 打开时才开始订阅会话');
  root.aboutToAppear();
  assert.equal(typeof observer, 'function', 'aboutToAppear 后应已订阅会话');
  root.build();
  return {
    model: root.model,
    get navigator() { return navInstance?.navigator ?? null; },
    get navigationMountCount() { return navigationMountCount; },
    get top() { return navInstance?.navigator.paths.top; },
    get dialogs() { root.build(); return exitDialogs; },
    get mergeDialog() { root.build(); return mergeDialogProps; },
    publish(session) {
      observer(session);
      root.build();
    },
    publishMergeDialog(dialog) {
      mergeObserver(dialog);
      root.build();
    },
    destroy() {
      root.aboutToDisappear();
      unmountNavigation();
      assert.equal(observer, undefined, '根页面销毁时应取消会话订阅');
      assert.equal(mergeObserver, undefined, '根页面销毁时应取消游客合并弹窗订阅');
    }
  };
}

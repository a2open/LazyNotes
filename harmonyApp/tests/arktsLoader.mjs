import { readFileSync } from 'node:fs';
import { registerHooks, stripTypeScriptTypes } from 'node:module';
import { fileURLToPath } from 'node:url';

const ARKUI_V2_DECORATORS = /^([ \t]*)@(?:ObservedV2|Trace|Computed)\b[ \t]*/gm;

/**
 * 生产代码遵循 ArkTS 无后缀导入并使用 V2 数据观测装饰器。
 * 在 Node.js ESM 单测中自动补全 .ets/.ts 后缀，并仅剥离 @ObservedV2/@Trace/@Computed 后交给原生 TS 执行。
 */
registerHooks({
  resolve(specifier, context, nextResolve) {
    try {
      return nextResolve(specifier, context);
    } catch (error) {
      if ((specifier.startsWith('./') || specifier.startsWith('../')) &&
        !specifier.endsWith('.ets') && !specifier.endsWith('.ts')) {
        for (const ext of ['.ets', '.ts']) {
          try {
            return nextResolve(`${specifier}${ext}`, context);
          } catch {
            // 继续尝试下一个候选后缀。
          }
        }
      }
      throw error;
    }
  },
  load(url, context, nextLoad) {
    // Node 默认只擦除类型，字符串枚举需要转为可执行的 JavaScript。
    if (url.endsWith('/SharedEnums.ts') || url.endsWith('/AppDestination.ts')) {
      const source = stripTypeScriptTypes(readFileSync(fileURLToPath(url), 'utf8'), { mode: 'transform' });
      return { format: 'module', source, shortCircuit: true };
    }
    if (!url.endsWith('.ets')) {
      return nextLoad(url, context);
    }
    const source = readFileSync(fileURLToPath(url), 'utf8').replace(ARKUI_V2_DECORATORS, '$1');
    return { format: 'module-typescript', source, shortCircuit: true };
  }
});

/** 只在加载页面模型时替换设备动态库，测试可在同一对象上提供所需的原生方法。 */
export async function loadWithNativeStub(path) {
  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      if (specifier === 'libkn.so') {
        return { url: 'data:text/javascript,export default {}', shortCircuit: true };
      }
      return nextResolve(specifier, context);
    }
  });
  try {
    const { default: kn } = await import('libkn.so');
    return { kn, ...await import(path) };
  } finally {
    hook.deregister();
  }
}

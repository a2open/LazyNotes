import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';

const enumReader = `// 原生枚举的 name 只声明为 string，仅接受共享声明中存在的成员。
function readEnumName<T extends string>(members: Readonly<Record<string, T>>, name: string, enumName: string): T {
  if (!Object.prototype.hasOwnProperty.call(members, name)) {
    throw new Error(\`未知的\${enumName}：\${name}\`);
  }
  return members[name];
}`;

/** 从 AKInterop 声明发现共享枚举，保留声明顺序供预览计算 ordinal。 */
export function renderSharedEnums(declarations: string): string {
  const header = '// 由 hvigor/generateSharedEnums.ts 根据 ffi_export.d.ts 生成，请勿手改。';
  const lines: string[] = [];
  // 先去掉文档注释，避免示例声明或花括号干扰类边界。
  const source = declarations.replace(/\/\*[\s\S]*?\*\/|\/\/[^\n]*/g, ' ');
  const classes = /export\s+declare\s+class\s+([^\s{]+)\s*\{([^}]*)\}/g;
  for (const [, name, body] of source.matchAll(classes)) {
    const compare = /\bcompareTo\s*\(\s*\w+\s*:\s*([^\s)]+)\s*\)\s*:\s*number\b/.exec(body);
    if (!/\breadonly\s+name\s*:\s*string\b/.test(body) ||
        !/\breadonly\s+ordinal\s*:\s*number\b/.test(body) || compare?.[1] !== name) {
      continue;
    }

    const getter = /\bstatic\s+get\s+([^\s(]+)\s*\(\s*\)\s*:\s*([^\s;]+)/g;
    const members = Array.from(body.matchAll(getter)).filter(match => match[2] === name).map(match => match[1]);
    if (!members.length) continue;
    // 声明格式变化时中止构建，避免只生成部分成员。
    if (members.length !== body.match(/\bstatic\b/g)?.length) {
      throw new Error(`无法完整解析 ${name} 的静态成员，请检查 ffi_export.d.ts`);
    }
    // 非空重载放在前面，笔记行等确定有值的调用点无需额外判空。
    const parse = `export function parse${name}`;
    const nullable = `${parse}(value: Shared.${name} | null | undefined): ${name} | null`;
    lines.push('', `/** 共享层 ${name} 的原生枚举名。 */`, `export enum ${name} {`,
      members.map(member => `  ${member} = '${member}'`).join(',\n'), '}', '',
      `/** 按名称转换原生 ${name}，未知名称会抛出异常。 */`,
      `${parse}(value: Shared.${name}): ${name};`,
      '/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */',
      `${nullable};`,
      `${nullable} {`,
      `  return value == null ? null : readEnumName(${name}, value.name, '${name}');`, '}');
  }
  if (!lines.length) return header + '\n';
  return [
    header,
    "import type * as Shared from '../../../cpp/types/libkn/ffi_export';",
    ...lines, '', enumReader, ''
  ].join('\n');
}

/** 在共享声明同步后生成枚举，内容相同时保留文件时间戳。 */
export function generateSharedEnums(appDir: string): void {
  const main = join(appDir, 'entry/src/main');
  const input = join(main, 'cpp/types/libkn/ffi_export.d.ts');
  const output = join(main, 'ets/core/generated/SharedEnums.ts');
  const source = renderSharedEnums(readFileSync(input, 'utf8'));
  if (!existsSync(output) || readFileSync(output, 'utf8') !== source) {
    mkdirSync(dirname(output), { recursive: true });
    writeFileSync(output, source);
  }
}

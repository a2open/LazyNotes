import assert from 'node:assert/strict';
import { stripTypeScriptTypes } from 'node:module';
import { test } from 'node:test';
import { renderSharedEnums } from '../hvigor/generateSharedEnums.ts';
// 直接执行本次生成的枚举，避免工作区里上次构建的产物掩盖生成器回归。
function loadEnums(declarations) {
  const source = stripTypeScriptTypes(renderSharedEnums(declarations), { mode: 'transform' });
  return import('data:text/javascript,' + encodeURIComponent(source));
}

const { ScrollMode, parseScrollMode } = await loadEnums(declaration('ScrollMode', 'Tail', 'Locate'));

test('转换原生枚举时拒绝其他枚举的名称和原型属性', () => {
  assert.equal(parseScrollMode({ name: 'Tail' }), ScrollMode.Tail);
  assert.equal(parseScrollMode({ name: 'Locate' }), ScrollMode.Locate);
  assert.throws(() => parseScrollMode({ name: 'Saved' }), /未知的ScrollMode：Saved/);
  assert.throws(() => parseScrollMode({ name: 'constructor' }), /未知的ScrollMode：constructor/);
});

test('空对象引用统一返回 null，缺失名称的对象仍然报错', () => {
  assert.equal(parseScrollMode(null), null);
  assert.equal(parseScrollMode(undefined), null);
  assert.throws(() => parseScrollMode({}), /未知的ScrollMode：undefined/);
});

function declaration(name, ...members) {
  return `export declare class ${name} {
    ${members.map(member => `static get ${member}(): ${name}`).join('\n')}
    readonly name: string
    readonly ordinal: number
    compareTo(other: ${name}): number
  }`;
}

test('自动发现新类型，改名和删除后不再导出原枚举', async () => {
  const existing = declaration('ViewState', 'Loading');
  const renamed = existing + '\r\n' + declaration('PositionMode', 'Tail', 'Locate');
  const exports = await loadEnums(renamed);
  assert.deepEqual(Object.values(exports.ViewState), ['Loading']);
  assert.equal(exports.parsePositionMode({ name: 'Locate' }), 'Locate');
  assert.equal(exports.parsePositionMode(null), null);
  assert.equal(exports.ScrollMode, undefined);
  assert.equal(exports.parseScrollMode, undefined);
  const remaining = await loadEnums(existing);
  assert.equal(remaining.PositionMode, undefined);
  assert.equal(remaining.parsePositionMode, undefined);
});

test('保留原生类型与可空重载，非空重载优先', () => {
  // 类型会在执行前擦除，单独核对公开签名，忽略换行和缩进。
  const source = renderSharedEnums(declaration('PositionMode', 'Tail')).replace(/\s+/g, '');
  assert.ok(source.includes('importtype*asSharedfrom'));
  const required = source.indexOf('exportfunctionparsePositionMode(value:Shared.PositionMode):PositionMode;');
  const optional = source.indexOf('exportfunctionparsePositionMode(value:Shared.PositionMode|null|undefined):PositionMode|null;');
  assert.ok(required >= 0 && optional > required);
});

test('共享枚举增删成员后按声明顺序导出', async () => {
  const initial = await loadEnums(declaration('SaveStatus', 'Saved', 'Pending'));
  assert.deepEqual(Object.values(initial.SaveStatus), ['Saved', 'Pending']);
  const updated = await loadEnums(declaration('SaveStatus', 'Pending', 'Retrying'));
  assert.deepEqual(Object.values(updated.SaveStatus), ['Pending', 'Retrying']);
  assert.throws(() => updated.parseSaveStatus({ name: 'Saved' }), /未知的SaveStatus/);
});

test('跳过注释中的示例和只具备部分枚举特征的普通类', () => {
  const example = declaration('Sample', 'Ignored');
  const ordinary = [
    `/** ${example} */`,
    declaration('Row'),
    example.replace('readonly name: string', ''),
    example.replace('readonly ordinal: number', ''),
    example.replace('compareTo(other: Sample)', 'compareTo(other: Item)'),
    example.replace('Ignored(): Sample', 'Ignored(): Item')
  ];
  assert.doesNotMatch(renderSharedEnums(ordinary.join('\n')), /export enum/);
});

test('只识别出部分静态成员时拒绝生成', () => {
  const changed = declaration('SaveStatus', 'Saved', 'Pending').replace('get Pending()', 'readonly Pending');
  assert.throws(() => renderSharedEnums(changed), /无法完整解析 SaveStatus/);
});

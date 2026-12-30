import assert from 'node:assert/strict';
import { test } from 'node:test';
import { renderSharedEnums } from '../hvigor/generateSharedEnums.ts';
import './arktsLoader.mjs';

const { ScrollMode, parseScrollMode } = await import('../entry/src/main/ets/core/generated/SharedEnums');

test('转换原生枚举时拒绝其他枚举的名称和原型属性', () => {
  assert.equal(parseScrollMode({ name: 'Tail' }), ScrollMode.Tail);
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

test('自动发现新类型，改名和删除后不再生成原枚举', () => {
  const existing = declaration('ViewState', 'Loading');
  const render = name => renderSharedEnums(existing + '\r\n' + declaration(name, 'Tail', 'Locate'));
  assert.match(render('ScrollMode'), /export enum ScrollMode/);
  const renamed = render('PositionMode');
  assert.match(renamed, /export enum PositionMode/);
  assert.match(renamed, /import type \* as Shared from/);
  assert.ok(renamed.includes('export function parsePositionMode(value: Shared.PositionMode): PositionMode;'));
  assert.ok(renamed.includes('parsePositionMode(value: Shared.PositionMode | null | undefined): PositionMode | null;'));
  assert.ok(renamed.includes("readEnumName(PositionMode, value.name, 'PositionMode')"));
  assert.match(renamed, /export enum ViewState/);
  assert.doesNotMatch(renamed, /ScrollMode/);
  assert.doesNotMatch(renderSharedEnums(existing), /PositionMode/);
});

test('共享枚举增删成员后按声明顺序生成', () => {
  const render = (...members) => renderSharedEnums(declaration('SaveStatus', ...members));
  assert.match(render('Saved', 'Pending'), /Saved = 'Saved',\n  Pending = 'Pending'/);
  const updated = render('Pending', 'Retrying');
  assert.match(updated, /Pending = 'Pending',\n  Retrying = 'Retrying'/);
  assert.doesNotMatch(updated, /Saved/);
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

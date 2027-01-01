import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';
import './arktsLoader.mjs';

test('气泡标签落库或同 ID 重命名后刷新节点，未变化时保持复用', () => {
  const source = readFileSync(
    new URL('../entry/src/main/ets/feature/timeline/components/NoteBubbleTags.ets', import.meta.url),
    'utf8'
  );
  const key = runInNewContext(stripTypeScriptTypes(source.match(/\.key\((.*)\)$/m)[1]));
  const tag = { id: 't1', name: '旧标签' };
  assert.notEqual(key({ ...tag, id: null }), key(tag));
  assert.notEqual(key({ ...tag, name: '工作' }), key(tag));
  assert.equal(key({ ...tag }), key(tag));
});

const { layoutTags } = await import('../entry/src/main/ets/feature/timeline/components/TagFlowLayout.ts');

test('短标签按内容收缩，计入间距后恰好放下时仍在同一行', () => {
  const short = { width: 40, height: 22 };
  assert.deepEqual(layoutTags([short], 120), { width: 40, height: 22, positions: [{ x: 0, y: 0 }] });
  assert.deepEqual(layoutTags([short, short], 86), {
    width: 86, height: 22, positions: [{ x: 0, y: 0 }, { x: 46, y: 0 }]
  });
});

test('折行标签按实测高度参与排布，下一行避开上一行最高的标签', () => {
  const sizes = [{ width: 60, height: 40 }, { width: 30, height: 22 }, { width: 100, height: 58 }];
  assert.deepEqual(layoutTags(sizes, 100), {
    width: 100, height: 103, positions: [{ x: 0, y: 0 }, { x: 66, y: 0 }, { x: 0, y: 45 }]
  });
});

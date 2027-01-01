import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';
import './arktsLoader.mjs';
const { parseScrollMode, ScrollMode } = await import('../entry/src/main/ets/core/generated/SharedEnums.ts');

// 保留列表实际滚动逻辑，只替换 ArkUI 渲染、下一帧调度与 Scroller。
const source = readFileSync(new URL('../entry/src/main/ets/feature/timeline/components/TimelineList.ets',
  import.meta.url), 'utf8');
const logic = source.slice(source.indexOf('export struct TimelineList'), source.indexOf('  build()'))
  .replace('export struct TimelineList', 'class TimelineList')
  .replace(/@(Param|Event|Monitor\('[^']+'\))/g, '');

function fixture() {
  const frames = [];
  const calls = [];
  const list = runInNewContext(stripTypeScriptTypes(logic + '}\nnew TimelineList()'), {
    parseScrollMode, ScrollMode, ScrollAlign: { START: 'start', END: 'end' },
    Scroller: class {
      scrollToIndex(...args) { calls.push(args); }
    }
  });
  list.getUIContext = () => ({ postFrameCallback: event => frames.push(event.onFrame) });
  list.onAcknowledgeScroll = id => calls.push(id);
  list.rows = [{ id: 'a' }, { id: 'b' }];
  return { list, frames, calls };
}

test('同帧定位覆盖默认滚动，按最新顺序只跳一次，重复选择可重新定位', () => {
  const { list, frames, calls } = fixture();
  list.scrollRequest = { id: 'b', mode: { name: 'Tail' } };
  list.onScrollChange();
  list.scrollRequest = { id: 'a', mode: { name: 'Locate' } };
  list.onScrollChange();
  list.rows.reverse();
  assert.equal(frames.length, 1);
  frames.shift()();
  assert.deepEqual(calls, [[1, false, 'start'], 'a']);
  list.scrollRequest = null;
  list.onScrollChange();
  assert.equal(frames.length, 0);
  list.scrollRequest = { id: 'a', mode: { name: 'Locate' } };
  list.onScrollChange();
  frames.shift()();
  assert.deepEqual(calls, [[1, false, 'start'], 'a', [1, false, 'start'], 'a']);
});

test('目标撤销或删除时不回执，后续发送仍定位到末尾', () => {
  const { list, frames, calls } = fixture();
  list.scrollRequest = { id: 'a', mode: { name: 'Locate' } };
  list.onScrollChange();
  list.scrollRequest = null;
  frames.shift()();
  list.scrollRequest = { id: 'a', mode: { name: 'Locate' } };
  list.onScrollChange();
  list.rows.shift();
  frames.shift()();
  assert.deepEqual(calls, []);
  list.scrollRequest = { id: 'b', mode: { name: 'Tail' } };
  list.onScrollChange();
  frames.shift()();
  assert.deepEqual(calls, [[0, false, 'end'], 'b']);
});

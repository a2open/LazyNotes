import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';

// Node 不渲染 ArkUI，直接执行顶栏的测量和定位方法，用模拟节点记录布局结果。
const source = readFileSync(new URL('../entry/src/main/ets/ui/component/PageTopBar.ets', import.meta.url), 'utf8');
const padding = source.match(/^\s*const\s+SIDE_PADDING\s*=\s*[^;]+;/m)[0];
const methods = source.match(/^\s*onMeasureSize\s*\([\s\S]*?^}/m)[0];
const bar = runInNewContext(stripTypeScriptTypes(`${padding}\nnew class {\n${methods}`));

function node(width, height) {
  return {
    measure({ maxWidth }) {
      this.measureResult = { width: Math.min(width, maxWidth), height };
      return this.measureResult;
    },
    layout({ x, y }) {
      this.x = x;
      this.y = y;
    }
  };
}

test('顶栏按较宽一侧留白，长标题居中且不会挤压操作按钮', () => {
  for (const [width, left, right, expected] of [
    [300, 44, 88, 112], [300, 44, 44, 200], [300, 44, 0, 200],
    [300, 0, 0, 288], [230, 44, 88, 42], [180, 44, 88, 0]
  ]) {
    const children = [node(left, 44), node(500, 20), node(right, 44)];
    const [back, title, actions] = children;
    const size = bar.onMeasureSize({}, children, { maxWidth: width, maxHeight: 800 });
    bar.onPlaceChildren(size, children, {});
    assert.equal(title.measureResult.width, expected);
    assert.equal(title.x + expected / 2, width / 2);
    assert.equal(title.y, 17);
    assert.equal(back.x, 6);
    assert.equal(actions.x + right, width - 6);
    assert.equal(actions.measureResult.width, right);
  }
});

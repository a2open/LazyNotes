import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';
import './arktsLoader.mjs';

const { ViewState } = await import('../entry/src/main/ets/core/generated/SharedEnums');

// Node 不渲染 ArkUI。只替换 Stack 容器语法和样式，执行实际的状态分支与插槽调用。
const source = readFileSync(new URL('../entry/src/main/ets/ui/layout/StateLayout.ets', import.meta.url), 'utf8');
const build = source.match(/export struct StateLayout \{[\s\S]*?(^  build\(\) \{[\s\S]*?^  \})/m)[1]
  .replace(/Stack\((.*)\) \{/, 'Stack($1); {')
  .replace(/^\s*\..*$/gm, '');

function render(state, slots = {}) {
  const calls = [];
  const page = runInNewContext(`new class { ${build} }`, {
    ViewState,
    Alignment: { TopStart: '左上', Center: '居中' },
    Stack: ({ alignContent }) => calls.push(alignContent),
    StateLoadingView: () => calls.push('加载中'),
    StateFailureView: ({ onRetry }) => calls.push(onRetry),
    StateEmptyView: ({ description }) => calls.push(description)
  });
  Object.assign(page, { state, content: () => calls.push('成功内容') }, slots);
  page.build();
  return calls;
}

test('只有成功态构建业务内容，默认占位居中，失败态透传重试回调', () => {
  const onRetry = () => {};
  assert.deepEqual(render(ViewState.Loading), ['居中', '加载中']);
  assert.deepEqual(render(ViewState.Failure, { onRetry }), ['居中', onRetry]);
  assert.deepEqual(render(ViewState.Failure), ['居中', undefined]);
  assert.deepEqual(render(ViewState.Empty), ['居中', '暂无内容']);
  assert.deepEqual(render(ViewState.Success), ['左上', '成功内容']);
});

test('自定义占位只构建当前状态的插槽，切回成功时跳过全部占位', () => {
  const calls = [];
  const slots = {
    loading: () => calls.push('加载'),
    failure: () => calls.push('失败'),
    empty: () => calls.push('空态')
  };
  for (const state of [ViewState.Loading, ViewState.Failure, ViewState.Empty]) {
    assert.deepEqual(render(state, slots), ['居中']);
  }
  assert.deepEqual(render(ViewState.Success, slots), ['左上', '成功内容']);
  assert.deepEqual(calls, ['加载', '失败', '空态']);
});

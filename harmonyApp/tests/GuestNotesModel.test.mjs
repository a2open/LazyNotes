import assert from 'node:assert/strict';
import { test } from 'node:test';
import { GuestNotesModel } from '../entry/src/main/ets/pages/GuestNotesModel.ts';

// 替身只验证页面与原生接口之间的时序。真实落盘由鸿蒙设备验收。
function session(overrides = {}) {
  const bridge = {
    previewTitle: () => '测试标题',
    readGuestNotes: async () => '[]',
    saveGuestNote: async () => assert.fail('不应写入'),
    ...overrides,
  };
  return new GuestNotesModel(bridge, '/sandbox/files');
}

test('首次读取为空，后续原样保留共享层返回的正文、ID 和顺序', async () => {
  const rows = [];
  const model = session({
    readGuestNotes: async dir => {
      assert.equal(dir, '/sandbox/files');
      return JSON.stringify(rows);
    },
    saveGuestNote: async (dir, input) => {
      assert.equal(dir, '/sandbox/files');
      const id = rows.length === 0 ? 'b' : 'a';
      rows.push({ id, body: input });
      return id;
    },
  });
  await model.reload();
  assert.equal(model.title, '测试标题');
  assert.equal(model.ready, true);
  assert.deepEqual(model.notes, []);
  for (const text of ['  第一行\n第二行 🌱', '再记一条']) {
    model.draft = text;
    await model.save();
    assert.equal(model.draft, '');
  }
  assert.deepEqual(model.notes, [{ id: 'b', body: '  第一行\n第二行 🌱' }, { id: 'a', body: '再记一条' }]);
});

test('校验拒绝或写入异常都保留输入且不刷新', async () => {
  let reads = 0;
  const model = session({
    readGuestNotes: async () => { reads++; return '[]'; },
    saveGuestNote: async (_, text) => {
      if (text === '  ') return '';
      throw new Error('模拟写入失败');
    },
  });
  await model.reload();
  for (const text of ['  ', '记得回信']) {
    model.draft = text;
    await model.save();
    assert.equal(model.draft, text);
    assert.ok(model.message);
    assert.equal(model.busy, false);
    assert.equal(model.ready, true);
  }
  assert.equal(reads, 1);
});

test('提交后刷新失败，只重试读取，不能重复写入', async () => {
  let writes = 0;
  let reads = 0;
  const model = session({
    saveGuestNote: async () => { writes++; return '1'; },
    readGuestNotes: async () => {
      if (++reads === 2) throw new Error('模拟读取失败');
      return writes ? '[{"id":"1","body":"原文"}]' : '[]';
    }
  });
  await model.reload();
  model.draft = '原文';
  await model.save();
  assert.equal(model.draft, '');
  assert.match(model.message, /已保存/);
  assert.equal(model.ready, false);
  model.draft = '新内容';
  await model.save();
  await model.reload();
  assert.equal(writes, 1);
  assert.deepEqual(model.notes, [{ id: '1', body: '原文' }]);
  assert.equal(model.draft, '新内容');
  assert.equal(model.message, '');
});

test('打开失败与空库分开显示，恢复后才允许写入', async () => {
  let attempts = 0;
  const model = session({ readGuestNotes: async () => {
    if (++attempts === 1) throw new Error('模拟打开失败');
    return '[]';
  } });
  await model.reload();
  assert.equal(model.ready, false);
  assert.match(model.message, /读取失败/);
  model.draft = '稍后保存';
  await model.save();
  assert.match(model.message, /读取失败/);
  await model.reload();
  assert.equal(model.ready, true);
  assert.equal(model.draft, '稍后保存');
});

test('写入中忽略连点和重读，完成时不清空新草稿', async () => {
  const pending = Promise.withResolvers();
  let writes = 0;
  let reads = 0;
  const model = session({
    readGuestNotes: async () => { reads++; return '[]'; },
    saveGuestNote: async () => { writes++; return pending.promise; },
  });
  await model.reload();
  model.draft = '原文';
  const saving = model.save();
  model.draft = '下一条';
  await model.save();
  await model.reload();
  assert.equal(model.busy, true);
  assert.equal(writes, 1);
  assert.equal(reads, 1);
  pending.resolve('1');
  await saving;
  assert.equal(model.draft, '下一条');
  assert.equal(reads, 2);
});

test('离开页面后丢弃迟到的读取结果', async () => {
  const pending = Promise.withResolvers();
  const model = session({ readGuestNotes: () => pending.promise });
  const loading = model.reload();
  model.close();
  pending.resolve('[{"id":"late","body":"旧内容"}]');
  await loading;
  assert.deepEqual(model.notes, []);
  assert.equal(model.ready, false);
});

test('无效快照保留上次成功的内容，避免把损坏的数据当作空库', async () => {
  let json = '[{"id":"1","body":"原文"}]';
  const model = session({ readGuestNotes: async () => json });
  await model.reload();
  for (json of ['{', 'null', '[{"id":"1"}]']) {
    await model.reload();
    assert.equal(model.ready, false);
    assert.match(model.message, /读取失败/);
    assert.deepEqual(model.notes, [{ id: '1', body: '原文' }]);
  }
});

test('页面退出后写入才完成，不再发起读取或修改草稿', async () => {
  const pending = Promise.withResolvers();
  let reads = 0;
  const model = session({
    readGuestNotes: async () => { reads++; return '[]'; },
    saveGuestNote: () => pending.promise,
  });
  await model.reload();
  model.draft = '提交中的正文';
  const saving = model.save();
  model.close();
  pending.resolve('1');
  await saving;
  assert.equal(reads, 1);
  assert.equal(model.draft, '提交中的正文');
});

import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';
import './arktsLoader.mjs';

const { parseSaveStatus, SaveStatus } =
  await import('../entry/src/main/ets/core/generated/SharedEnums.ts');

const rowSource = readFileSync(
  new URL('../entry/src/main/ets/feature/timeline/components/NoteRowItem.ets', import.meta.url),
  'utf8'
);
const statusBuilder = rowSource.match(/@Builder\s+saveStatus\(\)\s*\{[\s\S]*?^  \}/m)[0]
  .replace('@Builder', '');

const interactionSource = readFileSync(
  new URL('../entry/src/main/ets/feature/timeline/components/NoteRowInteraction.ets', import.meta.url),
  'utf8'
);
const maxWidthExpr = interactionSource.match(/maxWidth:\s*([\s\S]*?)\n\s*\}\)/)[1];

function renderStatus(note, canWrite = true) {
  const buttons = [];
  const spinners = [];
  const calls = [];
  const chain = target => ({
    width() { return this; },
    height() { return this; },
    color() { return this; },
    margin() { return this; },
    backgroundColor() { return this; },
    accessibilityText(text) { target.accessibilityText = text; return this; },
    enabled(flag) { target.enabled = flag; return this; },
    onClick(fn) { target.onClick = fn; return this; }
  });
  // 触发 saveStatus 中 Button 的子块提取图标。
  const patched = statusBuilder.replace(/Button\(([^)]+)\)\s*\{([\s\S]*?)\n\s*\}/g, '(() => { const b = Button($1); $2; return b; })()');
  const patchedView = runInNewContext(`new class { ${patched} }`, {
    SaveStatus,
    ButtonType: { Circle: 1 },
    Color: { Transparent: 0 },
    $r: key => key,
    Button() {
      const record = { icon: null, enabled: true, accessibilityText: '', onClick: null };
      buttons.push(record);
      return chain(record);
    },
    Image(src) {
      if (buttons.length > 0) buttons.at(-1).icon = src;
      return chain({});
    },
    LoadingProgress() {
      const record = { accessibilityText: '' };
      spinners.push(record);
      return chain(record);
    }
  });
  patchedView.note = note;
  patchedView.status = parseSaveStatus(note.saveStatus);
  patchedView.canWrite = canWrite;
  patchedView.onRetrySave = id => calls.push(['retrySave', id]);
  patchedView.onRetrySync = () => calls.push(['retrySync']);
  patchedView.saveStatus();
  return { buttons, spinners, calls };
}

test('NoteRowItem 区分云端同步失败感叹号、本地保存失败重试和保存中进度，并正确分发回调', () => {
  const syncFailed = renderStatus(
    { id: 'cloud-1', saveStatus: { name: SaveStatus.Saved }, syncFailed: true },
    false
  );
  assert.equal(syncFailed.buttons.length, 1);
  assert.equal(syncFailed.buttons[0].icon, 'app.media.note_sync_error');
  assert.equal(syncFailed.buttons[0].accessibilityText, '同步失败，点击重试');
  assert.equal(syncFailed.buttons[0].enabled, true);
  syncFailed.buttons[0].onClick();
  assert.deepEqual(syncFailed.calls, [['retrySync']]);

  const localFailedReadOnly = renderStatus(
    { id: 'local-1', saveStatus: { name: SaveStatus.Failed }, syncFailed: false },
    false
  );
  assert.equal(localFailedReadOnly.buttons.length, 1);
  assert.equal(localFailedReadOnly.buttons[0].icon, 'app.media.note_retry_error');
  assert.equal(localFailedReadOnly.buttons[0].accessibilityText, '保存失败，点击重试');
  assert.equal(localFailedReadOnly.buttons[0].enabled, false);

  const localFailedWritable = renderStatus(
    { id: 'local-2', saveStatus: { name: SaveStatus.Failed }, syncFailed: false },
    true
  );
  assert.equal(localFailedWritable.buttons[0].enabled, true);
  localFailedWritable.buttons[0].onClick();
  assert.deepEqual(localFailedWritable.calls, [['retrySave', 'local-2']]);

  const saving = renderStatus(
    { id: 'saving-1', saveStatus: { name: SaveStatus.Saving }, syncFailed: false },
    true
  );
  assert.equal(saving.buttons.length, 0);
  assert.equal(saving.spinners.length, 1);
  assert.equal(saving.spinners[0].accessibilityText, '保存中');

  const normal = renderStatus(
    { id: 'ok-1', saveStatus: { name: SaveStatus.Saved }, syncFailed: false },
    true
  );
  assert.equal(normal.buttons.length, 0);
  assert.equal(normal.spinners.length, 0);
});

test('NoteRowInteraction 在云端同步失败时与本地保存失败/保存中一样预留 48vp 左侧状态宽度', () => {
  const compute = new Function('SaveStatus', `return (${maxWidthExpr});`);
  assert.equal(compute.call({ status: SaveStatus.Saved, syncFailed: false }, SaveStatus), '100%');
  assert.equal(compute.call({ status: SaveStatus.Saved, syncFailed: true }, SaveStatus), 'calc(100% - 48vp)');
  assert.equal(compute.call({ status: SaveStatus.Failed, syncFailed: false }, SaveStatus), 'calc(100% - 48vp)');
  assert.equal(compute.call({ status: SaveStatus.Saving, syncFailed: false }, SaveStatus), 'calc(100% - 48vp)');
});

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

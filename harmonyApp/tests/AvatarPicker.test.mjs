import assert from 'node:assert/strict';
import { test } from 'node:test';
import { context, fixture } from './avatarPickerFixture.mjs';

test('系统相册一次只选一张，等待期间忽略重复点击，取消不移交或删除文件', async () => {
  const selection = Promise.withResolvers();
  const { picker, events } = fixture({ select: () => selection.promise });
  const first = picker.pick(context, assert.fail);
  assert.ok(picker.picking);
  await picker.pick(context, assert.fail);
  selection.resolve({ photoUris: [] });
  await first;
  assert.deepEqual(events, [['image', 1]]);
  assert.equal(picker.picking, false);
  assert.equal(picker.failed, false);
});

test('第二次选择复用缓存目录，按比例缩小并还原方向，只移交不同的私有 JPEG', async () => {
  const { picker, events } = fixture({ orientation: 'Right-top' });
  const accepted = [];
  for (let i = 0; i < 2; i++) {
    await picker.pick(context, path => { accepted.push(path); return true; });
  }
  assert.deepEqual(accepted, ['/cache/avatars/avatar_1.jpg', '/cache/avatars/avatar_2.jpg']);
  const encoded = [{ width: 512, height: 288 }, ['rotate', 90], ['output', 'image/jpeg', 90],
    'output', 'packer', 'pixels', 'source', 'input'];
  assert.deepEqual(events, [['image', 1], ['mkdir', '/cache/avatars'], ...encoded, ['image', 1], ...encoded]);
  assert.equal(picker.failed, false);
});

test('编码失败仍关闭两个文件并释放图片资源，只清理未完成的缩略图', async () => {
  const { picker, events } = fixture({ pack: () => { throw new Error('编码失败'); } });
  await picker.pick(context, assert.fail);
  assert.equal(picker.failed, true);
  assert.equal(picker.picking, false);
  assert.deepEqual(events.slice(-6), ['output', 'packer', 'pixels', 'source', 'input',
    ['unlink', '/cache/avatars/avatar_1.jpg']]);
});

test('页面退出后才完成的缩略图由选图器回收，不报告读取失败', async () => {
  const pending = Promise.withResolvers();
  const { picker, events } = fixture({ pack: () => pending.promise });
  let open = true;
  const result = picker.pick(context, () => open);
  open = false;
  pending.resolve();
  await result;
  assert.deepEqual(events.at(-1), ['unlink', '/cache/avatars/avatar_1.jpg']);
  assert.equal(picker.failed, false);
});

test('读取失败保留旧头像，重试取消后清除本次选图错误', async () => {
  let retry = false;
  const { picker, events } = fixture({
    select() {
      if (!retry) throw new Error('读取失败');
      return { photoUris: [] };
    }
  });
  await picker.pick(context, assert.fail);
  assert.equal(picker.failed, true);
  retry = true;
  await picker.pick(context, assert.fail);
  assert.equal(picker.failed, false);
  assert.deepEqual(events, [['image', 1], ['image', 1]]);
});

test('相册等待期间调用 cancel 后跳过解码写盘，不再响应后续 pick', async () => {
  const selection = Promise.withResolvers();
  const { picker, events } = fixture({ select: () => selection.promise });
  const pending = picker.pick(context, assert.fail);
  picker.cancel();
  selection.resolve({ photoUris: ['photo://original'] });
  await pending;
  await picker.pick(context, assert.fail);
  assert.deepEqual(events, [['image', 1]]);
  assert.equal(picker.picking, false);
  assert.equal(picker.failed, false);
});

test('编码期间调用 cancel 不移交文件且回收缩略图，异常也不报告失败', async () => {
  const packStarted = Promise.withResolvers();
  const packDone = Promise.withResolvers();
  const { picker, events } = fixture({
    pack() {
      packStarted.resolve();
      return packDone.promise;
    }
  });
  const pending = picker.pick(context, assert.fail);
  await packStarted.promise;
  picker.cancel();
  packDone.resolve();
  await pending;
  assert.deepEqual(events.at(-1), ['unlink', '/cache/avatars/avatar_1.jpg']);
  assert.equal(picker.picking, false);
  assert.equal(picker.failed, false);

  const failedStart = Promise.withResolvers();
  const failedPack = Promise.withResolvers();
  const { picker: failingPicker, events: failingEvents } = fixture({
    pack() {
      failedStart.resolve();
      return failedPack.promise;
    }
  });
  const failing = failingPicker.pick(context, assert.fail);
  await failedStart.promise;
  failingPicker.cancel();
  failedPack.reject(new Error('编码中断'));
  await failing;
  assert.deepEqual(failingEvents.at(-1), ['unlink', '/cache/avatars/avatar_1.jpg']);
  assert.equal(failingPicker.picking, false);
  assert.equal(failingPicker.failed, false);
});

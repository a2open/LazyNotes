import assert from 'node:assert/strict';
import { test } from 'node:test';
import { formatNoteTime } from '../entry/src/main/ets/ui/format/NoteTimeFormatter.ts';

test('搜索结果按本地日历精简时间，跨年时优先显示昨天', () => {
  const note = BigInt(new Date(2026, 11, 31, 9, 5).getTime());
  assert.equal(formatNoteTime(note, new Date(2026, 11, 31)), '09:05');
  assert.equal(formatNoteTime(note, new Date(2027, 0, 1)), '昨天 09:05');
  assert.equal(formatNoteTime(note, new Date(2027, 0, 2)), '2026年12月31日 09:05');
  const earlier = BigInt(new Date(2026, 0, 3, 23, 59).getTime());
  assert.equal(formatNoteTime(earlier, new Date(2026, 0, 5)), '1月3日 23:59');
});

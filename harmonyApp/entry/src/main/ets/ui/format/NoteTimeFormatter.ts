/** 以本地日历区分今天、昨天、当年和跨年，昨天优先于跨年。 */
export function formatNoteTime(ms: bigint, today: Date = new Date()): string {
  const date = new Date(Number(ms));
  const time = date.getHours().toString().padStart(2, '0') + ':' + date.getMinutes().toString().padStart(2, '0');
  if (date.toDateString() === today.toDateString()) {
    return time;
  }
  const yesterday = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 1);
  if (date.toDateString() === yesterday.toDateString()) {
    return '昨天 ' + time;
  }
  const year = date.getFullYear() === today.getFullYear() ? '' : date.getFullYear() + '年';
  return `${year}${date.getMonth() + 1}月${date.getDate()}日 ${time}`;
}

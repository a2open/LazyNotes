package com.lazynotes.android.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 按与时间线一致的本地日历规则格式化笔记创建时间。
 *
 * @param createdAtMs 笔记创建时间戳（Unix 毫秒）。
 * @param nowMs 用于判定今天/昨天的当前时间戳（Unix 毫秒）。
 * @param zone 本地日历时区。
 */
internal fun formatNoteTimestamp(
    createdAtMs: Long,
    nowMs: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val dt = Instant.ofEpochMilli(createdAtMs).atZone(zone)
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val date: LocalDate = dt.toLocalDate()
    val time = "%02d:%02d".format(dt.hour, dt.minute)
    return when {
        date == today -> time
        date == today.minusDays(1) -> "昨天 $time"
        date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日 $time"
        else -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 $time"
    }
}

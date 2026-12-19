package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note

/** 本地时区下的日期与时分分量（[month] 取值 1..12），用于时间标签格式化与同日判断。 */
internal data class LocalStamp(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int) {
    fun sameDate(other: LocalStamp) = year == other.year && month == other.month && day == other.day
}

// 使用本地日历提供的日界，夏令时切换时一天可能不等于 24 小时。
internal class TimelineCalendar(
    val todayStartMs: Long,
    val tomorrowStartMs: Long,
    val local: (Long) -> LocalStamp,
) {
    private val today = local(todayStartMs)
    // 取当天零点前 1ms 映射“昨天”的日期，避免直接减 24h 在夏令时切换日出错。
    private val yesterday = local(todayStartMs - 1)

    private fun label(stamp: LocalStamp): String {
        val time = stamp.hour.toString().padStart(2, '0') + ":" + stamp.minute.toString().padStart(2, '0')
        val date = "${stamp.month}月${stamp.day}日"
        return when {
            stamp.sameDate(today) -> time
            stamp.sameDate(yesterday) -> "昨天 $time"
            stamp.year == today.year -> "$date $time"
            else -> "${stamp.year}年$date $time"
        }
    }

    /**
     * 将笔记列表转为带时间分组标签的展示行。
     * 前置条件：[notes] 必须已按 `createdAtMs` 升序排列。
     */
    fun rows(notes: List<Note>): List<NoteRow> {
        var previous: LocalStamp? = null
        return notes.mapIndexed { index, note ->
            val stamp = local(note.createdAtMs)
            // 跨日或与上一条间隔超过 5 分钟（300_000ms）时才显示时间标签。
            val show = previous?.sameDate(stamp) != true ||
                note.createdAtMs - notes[index - 1].createdAtMs > 300_000L
            previous = stamp
            NoteRow(note.id, note.body, note.createdAtMs, if (show) label(stamp) else null)
        }
    }
}

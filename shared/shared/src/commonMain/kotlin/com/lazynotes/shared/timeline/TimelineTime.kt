package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note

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

    fun rows(notes: List<Note>): List<NoteRow> {
        var previous: LocalStamp? = null
        return notes.mapIndexed { index, note ->
            val stamp = local(note.createdAtMs)
            val show = previous?.sameDate(stamp) != true ||
                note.createdAtMs - notes[index - 1].createdAtMs > 300_000L
            previous = stamp
            NoteRow(note.id, note.body, note.createdAtMs, if (show) label(stamp) else null)
        }
    }
}

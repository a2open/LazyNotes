package com.lazynotes.shared.search

import com.lazynotes.shared.timeline.TimelineCalendar
import org.cpf.kotlin.akinterop.annotation.KNExportClass

/** 本地公历日期，月份从 1 开始，时区切换时保留年月日。 */
@KNExportClass(exportAll = true)
data class SearchDay(val year: Int, val month: Int, val day: Int)

/** 最近天数含今天。 */
@KNExportClass(exportAll = true)
enum class SearchPeriod { All, Today, LastWeek, LastMonth, Custom }

/** 自定义区间含首尾两日。 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class SearchDates internal constructor(
    val period: SearchPeriod = SearchPeriod.All,
    val start: SearchDay? = null,
    val end: SearchDay? = null,
)

internal data class Bounds(val from: Long = Long.MIN_VALUE, val until: Long? = null)

/** 取前一日最后一毫秒所在的日历，避免跨夏令时时减去固定时长。 */
internal class SearchCalendar(
    val calendarAt: (Long) -> TimelineCalendar,
    private val startOf: (SearchDay) -> Long?,
) {
    fun bounds(dates: SearchDates, today: TimelineCalendar): Bounds? {
        val days = when (dates.period) {
            SearchPeriod.All -> return Bounds()
            SearchPeriod.Today -> 1
            SearchPeriod.LastWeek -> 7
            SearchPeriod.LastMonth -> 30
            SearchPeriod.Custom -> {
                val from = dates.start?.let(startOf) ?: return null
                val last = dates.end?.let(startOf) ?: return null
                if (from > last) return null
                return Bounds(from, calendarAt(last).tomorrowStartMs)
            }
        }
        var start = today.todayStartMs
        repeat(days - 1) { start = calendarAt(start - 1).todayStartMs }
        return Bounds(start, today.tomorrowStartMs)
    }
}

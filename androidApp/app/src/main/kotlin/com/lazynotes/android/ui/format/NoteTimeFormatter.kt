package com.lazynotes.android.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * 同一结果列表共享的本地日历快照，日期、时区或语言变化后替换。
 *
 * @param zone 笔记时间使用的时区，默认跟随系统。
 * @param today 判定今天和昨天的基准日期，默认取该时区的当天。
 * @param locale 时分数字使用的语言环境，默认跟随系统。
 */
internal data class NoteTimeFormatter(
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val today: LocalDate = LocalDate.now(zone),
    private val locale: Locale = Locale.getDefault(),
) {
    private val yesterday = today.minusDays(1)

    /** 按本地日历格式化笔记创建时间（Unix 毫秒）。 */
    fun format(createdAtMs: Long): String {
        val dt = Instant.ofEpochMilli(createdAtMs).atZone(zone)
        val date = dt.toLocalDate()
        val time = "%02d:%02d".format(locale, dt.hour, dt.minute)
        return when {
            date == today -> time
            date == yesterday -> "昨天 $time"
            date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日 $time"
            else -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 $time"
        }
    }
}

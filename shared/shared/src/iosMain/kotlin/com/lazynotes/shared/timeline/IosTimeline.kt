@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.notesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import platform.Foundation.*

object IosTimeline {
    fun create(): TimelineStore = TimelineStore(
        CoroutineScope(Dispatchers.Main.immediate),
        { notesRepository() },
        ::iosCalendar,
    )
}

internal fun iosCalendar(now: Long): TimelineCalendar {
    val calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    calendar.timeZone = NSTimeZone.localTimeZone
    val start = calendar.startOfDayForDate(NSDate.dateWithTimeIntervalSince1970(now / 1000.0))
    val tomorrow = checkNotNull(calendar.dateByAddingUnit(NSCalendarUnitDay, 1, start, 0u))
    val units = NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or
        NSCalendarUnitHour or NSCalendarUnitMinute
    return TimelineCalendar(
        (start.timeIntervalSince1970 * 1000).toLong(),
        (tomorrow.timeIntervalSince1970 * 1000).toLong(),
    ) { ms ->
        val t = calendar.components(units, NSDate.dateWithTimeIntervalSince1970(ms / 1000.0))
        LocalStamp(t.year.toInt(), t.month.toInt(), t.day.toInt(), t.hour.toInt(), t.minute.toInt())
    }
}

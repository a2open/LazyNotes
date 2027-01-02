@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import platform.Foundation.*

/** iOS 平台的时间线工厂入口。 */
object IosTimeline {
    /**
     * 创建运行在主线程独立作用域上的 [TimelineStore]。
     * 因无外部父作用域，iOS 调用方在页面销毁时必须显式调用 `store.close()`，避免订阅与午夜定时器泄漏。
     */
    fun create(accountStore: AccountStore?, replaceDraft: (String) -> Unit): TimelineStore {
        val space = accountStore?.state?.value.noteSpace()
        return TimelineStore(
            parent = CoroutineScope(Dispatchers.Main.immediate),
            repository = { notesRepository(space) },
            calendarAt = ::iosCalendar,
            replaceDraft = replaceDraft,
            onRequestNoteSync = { accountStore?.requestNoteSync() },
        )
    }
}

/** 基于公历和当前系统本地时区构建 [TimelineCalendar]，正确处理夏令时切换日。 */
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

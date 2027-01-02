@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.search

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import com.lazynotes.shared.timeline.iosCalendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import platform.Foundation.*

/** Swift 检索入口，主执行器调用，页面释放时关闭。 */
object IosSearch {
    /** 创建独立检索会话，可传入预选标签。 */
    fun create(initialTagId: String?, accountStore: AccountStore?): SearchStore {
        val space = accountStore?.state?.value.noteSpace()
        return SearchStore(
            CoroutineScope(Dispatchers.Main.immediate),
            { notesRepository(space) },
            { notesRepository(space) },
            SearchCalendar(::iosCalendar, ::startOf),
            initialTagId,
        )
    }
}

private fun startOf(day: SearchDay): Long? {
    val calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    calendar.timeZone = NSTimeZone.localTimeZone
    val parts = NSDateComponents().apply {
        year = day.year.toLong()
        month = day.month.toLong()
        this.day = day.day.toLong()
    }
    val date = calendar.dateFromComponents(parts) ?: return null
    // Foundation 可能将无效日期顺延到下月，回读分量确认。
    val actual =
        calendar.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, date)
    if (actual.year != parts.year || actual.month != parts.month || actual.day != parts.day) return null
    return (calendar.startOfDayForDate(date).timeIntervalSince1970 * 1000).toLong()
}

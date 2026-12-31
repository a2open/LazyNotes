package com.lazynotes.shared.platform

import com.lazynotes.shared.search.SearchDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** 在设备本地时区核对日期换算，不假设一天固定为 24 小时。 */
class OhosCalendarTest {
    @Test
    fun customRangeCrossesYearBoundary() {
        val start = assertNotNull(ohosStartOf(SearchDay(2026, 12, 31)))
        val end = assertNotNull(ohosStartOf(SearchDay(2027, 1, 1)))
        val calendar = ohosCalendar(start)
        assertEquals(start, calendar.todayStartMs)
        assertEquals(end, calendar.tomorrowStartMs)
        assertEquals(31, calendar.local(end - 1).day)
        assertEquals(1, calendar.local(end).day)
    }

    @Test
    fun rejectsNormalizedInvalidDates() {
        assertNotNull(ohosStartOf(SearchDay(2024, 2, 29)))
        assertNull(ohosStartOf(SearchDay(2026, 2, 29)))
        assertNull(ohosStartOf(SearchDay(2026, 13, 1)))
    }
}

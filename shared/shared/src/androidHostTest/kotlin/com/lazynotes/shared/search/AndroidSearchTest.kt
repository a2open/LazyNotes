package com.lazynotes.shared.search

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AndroidSearchTest {
    // ST06：纽约的春季短日和秋季长日必须完整纳入自定义范围。
    @Test
    fun daylightSaving() {
        val calendar = androidSearchCalendar { ZoneId.of("America/New_York") }
        fun range(day: SearchDay) = calendar.bounds(
            SearchDates(SearchPeriod.Custom, day, day), calendar.calendarAt(0),
        )
        for ((day, hours) in listOf(SearchDay(2026, 3, 8) to 23, SearchDay(2026, 11, 1) to 25)) {
            val bounds = checkNotNull(range(day))
            assertEquals(hours * 3600000L, bounds.until!! - bounds.from)
        }
        assertNull(range(SearchDay(2026, 2, 30)))
    }
}

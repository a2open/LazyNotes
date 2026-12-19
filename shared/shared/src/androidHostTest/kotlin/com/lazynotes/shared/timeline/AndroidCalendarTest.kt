package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidCalendarTest {
    @Test fun dstAndZoneChange() {
        val now = Instant.parse("2026-03-08T16:00:00Z").toEpochMilli()
        val ny = androidCalendar(now, ZoneId.of("America/New_York"))
        assertEquals(23 * 3_600_000L, ny.tomorrowStartMs - ny.todayStartMs)
        val note = Note("A", "换时区", Instant.parse("2026-03-08T04:30:00Z").toEpochMilli())
        assertEquals("昨天 23:30", ny.rows(listOf(note)).single().timeLabel)
        val utc = androidCalendar(now, ZoneId.of("UTC"))
        assertEquals("04:30", utc.rows(listOf(note)).single().timeLabel)
    }
}

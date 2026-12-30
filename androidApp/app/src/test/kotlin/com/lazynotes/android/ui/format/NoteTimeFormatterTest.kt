package com.lazynotes.android.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteTimeFormatterTest {
    @Test
    fun relativeDatesFollowLocalMidnightAndYearBoundary() {
        val note = Instant.parse("2025-12-31T18:05:00Z").toEpochMilli()
        val today = LocalDate.of(2026, 1, 1)
        assertEquals("昨天 18:05", NoteTimeFormatter(ZoneOffset.UTC, today, Locale.US).format(note))
        assertEquals(
            "02:05",
            NoteTimeFormatter(ZoneOffset.ofHours(8), today, Locale.US).format(note)
        )
        assertEquals(
            "2025年12月31日 18:05",
            NoteTimeFormatter(ZoneOffset.UTC, today.plusDays(1), Locale.US).format(note),
        )
    }
}

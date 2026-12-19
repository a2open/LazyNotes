package com.lazynotes.shared.timeline

import android.content.Context
import com.lazynotes.shared.notes.notesRepository
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow

val TimelineStore.state: StateFlow<TimelineState> get() = states

fun createTimelineStore(context: Context, parent: CoroutineScope): TimelineStore {
    val app = context.applicationContext
    return TimelineStore(
        CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        { notesRepository(app) },
        ::androidCalendar,
    )
}

internal fun androidCalendar(now: Long, zone: ZoneId = ZoneId.systemDefault()): TimelineCalendar {
    val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return TimelineCalendar(
        date.atStartOfDay(zone).toInstant().toEpochMilli(),
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
    ) { ms ->
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        LocalStamp(t.year, t.monthValue, t.dayOfMonth, t.hour, t.minute)
    }
}

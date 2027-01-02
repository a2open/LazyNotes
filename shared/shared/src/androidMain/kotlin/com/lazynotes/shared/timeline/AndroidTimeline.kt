package com.lazynotes.shared.timeline

import android.content.Context
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * 创建绑定到 [parent] 生命周期的 [TimelineStore]。
 * 内部固定切换到 `Dispatchers.Main.immediate`，并持有 `applicationContext` 防止泄漏页面上下文。
 */
fun createTimelineStore(
    context: Context,
    parent: CoroutineScope,
    accountStore: AccountStore? = null,
    replaceDraft: (String) -> Unit
): TimelineStore {
    val app = context.applicationContext
    val space = accountStore?.state?.value.noteSpace()
    return TimelineStore(
        parent = CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        repository = { notesRepository(app, space) },
        calendarAt = ::androidCalendar,
        replaceDraft = replaceDraft,
        onRequestNoteSync = { accountStore?.requestNoteSync() },
    )
}

/** 按指定 [zone] 的本地日界构建 [TimelineCalendar]，正确处理夏令时切换日。 */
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

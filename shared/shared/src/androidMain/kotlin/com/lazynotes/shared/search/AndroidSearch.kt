package com.lazynotes.shared.search

import android.content.Context
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import com.lazynotes.shared.timeline.androidCalendar
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 绑定页面作用域，标签入口在第一次查询前完成预选。 */
fun createSearchStore(
    context: Context,
    parent: CoroutineScope,
    initialTagId: String? = null,
    accountStore: AccountStore? = null
): SearchStore {
    val app = context.applicationContext
    val space = accountStore?.state?.value.noteSpace()
    return SearchStore(
        CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        { notesRepository(app, space) },
        { notesRepository(app, space) },
        androidSearchCalendar(),
        initialTagId,
    )
}

internal fun androidSearchCalendar(zone: () -> ZoneId = ZoneId::systemDefault) =
    SearchCalendar({ androidCalendar(it, zone()) }) { day ->
        try {
            val date = LocalDate.of(day.year, day.month, day.day)
            date.atStartOfDay(zone())
                .takeIf { it.toLocalDate() == date }
                ?.toInstant()
                ?.toEpochMilli()
        } catch (_: DateTimeException) {
            null
        }
    }

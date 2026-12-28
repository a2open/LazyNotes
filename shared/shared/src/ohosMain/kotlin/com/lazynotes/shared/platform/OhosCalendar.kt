@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.platform

import com.lazynotes.shared.timeline.LocalStamp
import com.lazynotes.shared.timeline.TimelineCalendar
import kotlinx.cinterop.*
import platform.posix.*

/** 按本地日历推进到明天零点，交给系统重新判断夏令时。 */
internal fun ohosCalendar(now: Long): TimelineCalendar = memScoped {
    val date = localDate(now)
    date.tm_hour = 0
    date.tm_min = 0
    date.tm_sec = 0
    date.tm_isdst = -1
    val start = mktime(date.ptr)
    date.tm_mday++
    date.tm_isdst = -1
    val end = mktime(date.ptr)
    TimelineCalendar(start * 1000L, end * 1000L) { ms ->
        memScoped {
            val t = localDate(ms)
            LocalStamp(t.tm_year + 1900, t.tm_mon + 1, t.tm_mday, t.tm_hour, t.tm_min)
        }
    }
}

private fun MemScope.localDate(ms: Long): tm {
    val seconds = alloc<time_tVar>()
    seconds.value = ms.floorDiv(1000L)
    return checkNotNull(localtime_r(seconds.ptr, alloc<tm>().ptr)).pointed
}

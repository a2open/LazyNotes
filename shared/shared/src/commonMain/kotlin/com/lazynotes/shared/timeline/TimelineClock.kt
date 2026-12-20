package com.lazynotes.shared.timeline

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** 在 Store 主线程作用域内维护本地日历，随页面关闭取消午夜任务。 */
internal class TimelineClock(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val calendarAt: (Long) -> TimelineCalendar,
    private val onMidnight: () -> Unit,
) {
    var calendar = calendarAt(now())
        private set
    private var midnight: Job = scheduleMidnight()

    /** 前台恢复或时区变化后，旧日界可能已失效，替换定时任务。 */
    fun refresh() {
        midnight.cancel()
        calendar = calendarAt(now())
        midnight = scheduleMidnight()
    }

    private fun scheduleMidnight() = scope.launch {
        while (isActive) {
            // 按本地日界等待以兼容夏令时，日界已过时至少挂起 1ms，避免忙循环。
            delay((calendar.tomorrowStartMs - now()).coerceAtLeast(1L).milliseconds)
            calendar = calendarAt(now())
            onMidnight()
        }
    }
}

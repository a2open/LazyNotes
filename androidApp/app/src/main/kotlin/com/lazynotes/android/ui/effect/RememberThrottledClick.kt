package com.lazynotes.android.ui.effect

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * 返回供主线程调用的点击回调，首次立即执行，忽略的点击不会延长等待时间。
 * 每个调用位置独立计时，离开组合或更改间隔后重置。点击语义和无障碍标签由宿主控件提供。
 *
 * @param intervalMillis 两次有效点击的最小间隔，默认 500 毫秒，设为 0 时不限制。
 * @param onClick 有效点击时执行的最新回调，更新回调不会重置计时。
 */
@Composable
fun rememberThrottledClick(
    intervalMillis: Long = 500L,
    onClick: () -> Unit,
): () -> Unit {
    val currentOnClick by rememberUpdatedState(onClick)
    return remember(intervalMillis) {
        throttledClick(intervalMillis, SystemClock::elapsedRealtime) { currentOnClick() }
    }
}

internal fun throttledClick(
    intervalMillis: Long,
    nowMillis: () -> Long,
    onClick: () -> Unit,
): () -> Unit {
    require(intervalMillis >= 0) { "点击间隔不能为负数" }
    var lastAccepted: Long? = null
    return {
        val now = nowMillis()
        val last = lastAccepted
        if (last == null || now - last >= intervalMillis) {
            // 先记录时间，避免回调同步重入时重复执行。
            lastAccepted = now
            onClick()
        }
    }
}

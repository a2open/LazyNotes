package com.lazynotes.android.ui.effect

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow

/**
 * 仅在页面处于 RESUMED 时收集事件，暂停或离开组合时取消收集及正在执行的回调。
 *
 * @param flow 页面事件流，暂停期间是否缓存事件由上游决定。
 * @param onEvent 按顺序处理事件，更新回调不会重启收集。
 */
@Composable
fun <T> CollectEventEffect(flow: Flow<T>, onEvent: suspend (T) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnEvent by rememberUpdatedState(onEvent)

    LaunchedEffect(flow, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            flow.collect { currentOnEvent(it) }
        }
    }
}

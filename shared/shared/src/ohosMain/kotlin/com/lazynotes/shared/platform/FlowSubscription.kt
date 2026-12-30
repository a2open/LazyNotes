package com.lazynotes.shared.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.cpf.kotlin.akinterop.annotation.KNExportInterface

/** 鸿蒙调用方持有的单次订阅句柄。 */
@KNExportInterface(exportAll = true)
fun interface FlowSubscription {
    /** 在主线程取消本次收集，可重复调用，不影响同一作用域内的其他订阅。 */
    fun cancel()
}

/**
 * 在主线程作用域 [scope] 中独立收集状态，首个 [receive] 可能在返回句柄前执行。
 * 调用方负责取消自己的订阅，取消 [scope] 时所有子订阅一起结束。
 */
internal fun <T> StateFlow<T>.observe(
    scope: CoroutineScope,
    receive: (T) -> Unit
): FlowSubscription {
    val job = scope.launch { collect { receive(it) } }
    return FlowSubscription { job.cancel() }
}

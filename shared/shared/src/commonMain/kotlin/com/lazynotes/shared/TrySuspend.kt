package com.lazynotes.shared

import kotlinx.coroutines.CancellationException

/**
 * 挂起环境下的异常捕获辅助函数：直接透传协程取消信号，仅将业务/运行期 [Exception] 包装为失败结果。
 */
internal inline fun <R> trySuspend(block: () -> R): Result<R> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

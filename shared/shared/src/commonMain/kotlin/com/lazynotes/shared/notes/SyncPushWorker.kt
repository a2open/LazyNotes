package com.lazynotes.shared.notes

import com.lazynotes.shared.account.AuthRejectedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 限制单次传输时间，超时时云端可能已经提交，必须沿用原操作重试。 */
internal suspend fun attemptPush(push: suspend () -> PushReceipt): PushReceipt? = try {
    withTimeoutOrNull(30_000L) { push() }
} catch (error: CancellationException) {
    throw error
} catch (error: AuthRejectedException) {
    throw error
} catch (_: Exception) {
    null
}

/** 每个活跃会话仅运行一个消费者。后台通知和手动点击只唤醒它，不另起发送任务。 */
internal class SyncPushWorker(
    private val repository: RoomSyncRepository,
    private val push: suspend (SyncOperationEntity) -> PushReceipt,
) {
    // 待发内容以 Room 为准。一个唤醒信号就能消费整条队列，连续点击无需排队。
    private val wake = Channel<Unit>(Channel.CONFLATED)

    fun requestSync() {
        wake.trySend(Unit)
    }

    /** 会话失效时由父作用域取消。下次启动以相同 opId 恢复中断操作。 */
    suspend fun run(): Unit = coroutineScope {
        repository.recoverInterruptedOperations()
        launch { repository.observeHead().collect { if (it != null) requestSync() } }
        while (true) {
            wake.receive()
            while (true) {
                val op = repository.claimHead() ?: break
                if (send(op)) continue
                // 队首保持原位，网络恢复或手动重试可打断最长一分钟的退避。
                val backoff = (1000L shl op.attempts.coerceIn(0, 6)).coerceAtMost(60_000L)
                withTimeoutOrNull(backoff) { wake.receive() }
            }
        }
    }

    private suspend fun send(op: SyncOperationEntity): Boolean {
        val receipt = try {
            attemptPush { push(op) }
        } catch (error: AuthRejectedException) {
            repository.markFailed(op.opId)
            throw error
        }
        currentCoroutineContext().ensureActive()
        if (receipt == null) {
            // 超时和等待令牌续期都无法确认写入结果，保留原操作供下次重试。
            repository.markFailed(op.opId)
            return false
        }
        if (receipt.deleted && op.action == SyncAction.UPSERT) {
            repository.acceptRemoteDeletion(op.opId, receipt.serverSeq)
        } else {
            repository.acceptReceipt(op.opId, receipt.serverSeq)
        }
        return true
    }
}

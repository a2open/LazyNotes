package com.lazynotes.shared.sync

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
} catch (error: PushRejectedException) {
    throw error
} catch (_: Exception) {
    null
}

/** 每个活跃会话仅运行一个消费者。后台通知和手动点击只唤醒它，不另起发送任务。 */
internal class SyncWorker(
    private val repository: RoomSyncRepository,
    private val pull: (suspend (PullKey?) -> PullPage)? = null,
    private val report: (SyncPhase) -> Unit = {},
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
        // 即使本机没有待发操作，登录后也需要拉取另一台设备的修改。
        launch {
            var initial = true
            repository.observeTail().collect {
                if (initial || it != null) requestSync()
                initial = false
            }
        }
        while (true) {
            wake.receive()
            var failures = 0
            while (true) {
                report(SyncPhase.Running)
                val op = repository.claimHead()
                if (op == null) {
                    val fetch = pull ?: break
                    val cursor = repository.loadCursor()
                    val page = try {
                        fetch(cursor?.pullKey())
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: AuthRejectedException) {
                        throw error
                    } catch (_: Exception) {
                        report(SyncPhase.Failed)
                        withTimeoutOrNull(backoff(failures++)) { wake.receive() }
                        continue
                    }
                    currentCoroutineContext().ensureActive()
                    if (!repository.receivePage(cursor, page)) break
                    failures = 0
                    // 每页之间让新写入优先上传，网络请求期间不占用数据库事务。
                    continue
                }
                if (send(op)) continue
                report(SyncPhase.Failed)
                // 队首保持原位，网络恢复或手动重试可打断最长一分钟的退避。
                withTimeoutOrNull(backoff(op.attempts)) { wake.receive() }
            }
            val phase = when (repository.rejection()) {
                PushRejection.CONTENT_REJECTED -> SyncPhase.ContentRejected
                PushRejection.OP_ID_CONFLICT -> SyncPhase.Conflict
                null -> SyncPhase.Idle
            }
            report(phase)
        }
    }

    private fun backoff(attempts: Int) = (1000L shl attempts.coerceIn(0, 6)).coerceAtMost(60_000L)

    private suspend fun send(op: SyncOperationEntity): Boolean {
        val receipt = try {
            attemptPush { push(op) }
        } catch (error: PushRejectedException) {
            currentCoroutineContext().ensureActive()
            repository.markRejected(op.opId, error.reason)
            return true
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
            repository.acknowledgeOperation(op.opId, receipt.serverSeq)
        }
        return true
    }
}

/** 当前会话的同步执行阶段，供个人主页展示同步状态。 */
internal enum class SyncPhase { Running, Failed, ContentRejected, Conflict, Idle }

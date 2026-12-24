package com.lazynotes.shared.account

import com.lazynotes.shared.notes.AccessTokenRejectedException
import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.PushReceipt
import com.lazynotes.shared.notes.RoomSyncRepository
import com.lazynotes.shared.notes.SyncOperationEntity
import com.lazynotes.shared.notes.SyncPushWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 在账号主线程作用域内管理上传。换号先取消并等待旧任务，更新昵称或头像不影响发送。 */
internal class AccountUploads(
    private val session: AccountSession,
    private val open: suspend (NoteSpace.Account) -> RoomSyncRepository,
    private val tokens: () -> AuthTokens?,
    private val send: suspend (AuthTokens, SyncOperationEntity) -> PushReceipt,
    private val revoke: (SessionScope) -> Unit,
    private val refresh: () -> Unit,
) {
    private var worker: SyncPushWorker? = null

    fun requestSync() = worker?.requestSync()

    fun start(scope: CoroutineScope) = scope.launch {
        // 只按会话代次和权限切换消费者。collectLatest 等旧发送取消完成后才打开新账号的队列。
        session.state.map { it?.let { account -> account.scope to account.access } }
            .distinctUntilChanged().collectLatest { state ->
                val (owner, access) = state ?: return@collectLatest
                when (access) {
                    AccountAccess.Active -> upload(owner)
                    AccountAccess.Pending -> retryAccess(owner)
                    AccountAccess.ReauthenticationRequired -> Unit
                }
            }
    }

    // 断网冷启动或续期失败会进入 Pending，此时没有队列消费者，需要单独恢复认证。
    private suspend fun retryAccess(owner: SessionScope) {
        var wait = 5_000L
        while (isCurrent(owner, AccountAccess.Pending)) {
            delay(wait)
            if (isCurrent(owner, AccountAccess.Pending)) refresh()
            wait = (wait * 2).coerceAtMost(60_000L)
        }
    }

    private suspend fun upload(owner: SessionScope) {
        while (isCurrent(owner, AccountAccess.Active)) {
            try {
                val repo = open(NoteSpace.Account(owner.userId))
                val consumer = SyncPushWorker(repo) { op -> pushCurrent(owner, op) }
                worker = consumer
                consumer.run()
            } catch (error: CancellationException) {
                throw error
            } catch (_: AuthRejectedException) {
                return
            } catch (_: Exception) {
                // 本地库暂时不可用时重新打开，保留未完成操作。
                delay(5_000)
            } finally {
                worker = null
            }
        }
    }

    private suspend fun pushCurrent(owner: SessionScope, op: SyncOperationEntity): PushReceipt {
        check(isCurrent(owner, AccountAccess.Active))
        val current = checkNotNull(tokens())
        return try {
            val receipt = send(current, op)
            // 网络返回时可能已经切号。续期不改变会话代次，同一会话的成功回执仍可出队。
            currentCoroutineContext().ensureActive()
            check(isCurrent(owner, AccountAccess.Active))
            receipt
        } catch (error: AccessTokenRejectedException) {
            // 回前台时上传可能先于续期返回 401。复用已有刷新任务，队首按原 opId 退避重试。
            // 旧令牌的迟到响应无需再轮换已更新的凭据。
            if (tokens() === current && isCurrent(owner, AccountAccess.Active)) refresh()
            throw error
        } catch (error: AuthRejectedException) {
            // 仅当前令牌的明确拒绝可以终止会话，续期期间迟到的拒绝改用新令牌重试。
            if (tokens() !== current || !isCurrent(owner, AccountAccess.Active)) {
                throw AuthUnavailableException()
            }
            revoke(owner)
            throw error
        }
    }

    private fun isCurrent(owner: SessionScope, access: AccountAccess): Boolean {
        val account = session.state.value ?: return false
        return account.scope === owner && account.access == access
    }
}

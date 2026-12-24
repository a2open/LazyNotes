package com.lazynotes.shared.account

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds

/**
 * 最近一次操作的进度或结果。切换到 B 失败时，操作可以是 Rejected，账号 A 仍可保持 Active。
 * Unconfigured 表示缺少有效环境，Working 表示正在处理，Idle 表示操作已完成，游客也可以处于 Idle。
 * Rejected 表示认证被拒，Unavailable 表示服务或网络暂不可用，StorageError 表示本机凭据读写失败。
 */
enum class AccountOperation { Unconfigured, Idle, Working, Rejected, Unavailable, StorageError }

/**
 * 每个应用进程持有一个实例，主线程创建、调用及关闭。冷启动自动恢复，不阻塞游客界面。
 * 同时只执行一次认证。退出可中断在途请求，清理排在已开始的安全存储写入之后。
 */
class AccountStore internal constructor(
    parent: CoroutineScope,
    private val api: AuthApi?,
    private val vault: SessionVault,
    private val io: CoroutineDispatcher = Dispatchers.Default,
    private val dispose: () -> Unit = {},
) {
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + lifetime)
    private val session = AccountSession()
    private val status =
        MutableStateFlow(if (api == null) AccountOperation.Unconfigured else AccountOperation.Idle)

    /** 取消协程无法中断已开始的同步写入。退出清理须等旧任务释放锁，避免写回已删除的凭据。 */
    private val lock = Mutex()

    /** 正在执行的认证或清理任务。重复登录和刷新会被忽略，退出可以取消它。 */
    private var request: Job? = null

    /** 每次激活会话都重新计时，退出、失效或关闭时取消。 */
    private var renewal: Job? = null

    /** 仅在内存中持有。续期任务按实例判断自己是否仍对应最新一批令牌。 */
    private var active: Tokens? = null

    /** 即使平台暂时无法写标记，本进程也不能重新读取待删除的凭据。 */
    private var clearRequested = false

    /** 当前账号及访问权限。null 也可能表示冷启动尚未读完凭据，只有 Active 允许发起同步。 */
    val state = session.state

    /** 当前操作进度及可重试错误，不包含服务器原文或凭据。 */
    val operation = status.asStateFlow()

    init {
        // 等子任务全部结束再释放网络客户端，避免关闭时仍有请求在使用它。
        lifetime.invokeOnCompletion { dispose() }
        refresh()
    }

    /** 用邮箱和密码登录。验证账号并保存成功后才替换当前会话。 */
    fun login(email: String, password: String) = submit {
        finishPendingClear()
        // submit 传入的代码块以 AuthApi 为接收者。这里调用邮箱登录接口，取得令牌后还要核验访问权限。
        val tokens = login(email, password)
        try {
            verify(tokens)
        } catch (error: AuthRejected) {
            // 密码错误和其他账号核验失败不影响当前身份，当前账号被拒绝则必须停用。
            val current = state.value?.scope
            if (current?.userId == tokens.uid) reject(current)
            throw error
        }
        storage { save(tokens) }
        activate(session.start(tokens.uid), tokens)
    }

    /** 冷启动、恢复联网或即将过期时调用。刷新令牌轮换后先持久化，再核对账号。 */
    fun refresh() = submit(checkingSession = true) {
        // 退出失败后的重试只负责清理，不能用残留令牌重新登录。
        if (finishPendingClear()) return@submit
        val previous = state.value
        val saved = storage { restore() }
        if (saved == null && previous == null) return@submit
        if (saved == null || (previous != null && previous.userId != saved.uid)) {
            // 凭据在外部被移除或替换，不能沿用内存身份，也不清除别的账号的凭据。
            previous?.scope?.let(::invalidate)
            throw AuthRejected()
        }
        if (previous?.access == AccountAccess.ReauthenticationRequired) throw AuthRejected()
        // 冷启动先发布待验证身份。正常续期沿用原作用域，保留当前账号的资料和在途请求。
        val current = previous?.scope ?: session.start(saved.uid)
        try {
            val tokens = refresh(saved.refresh)
            if (tokens.uid != current.userId) throw AuthRejected()
            // 服务端轮换后旧令牌可能已失效。先保存新令牌，核验断网时才有凭据可重试。
            storage { save(tokens) }
            verify(tokens)
            activate(current, tokens)
        } catch (error: AuthRejected) {
            reject(current)
            throw error
        }
    }

    /** 立即移除内存身份，异步清理本机凭据，保留账号和笔记。遇到 StorageError 用 [refresh] 重试，等 Idle 再关闭。 */
    fun signOut() {
        if (!lifetime.isActive || api == null) return
        request?.cancel()
        clearRequested = true
        state.value?.scope?.let { session.signOut(it) }
        stopRenewal()
        submit { finishPendingClear() }
    }

    private suspend fun reject(current: SessionScope) {
        clearRequested = true
        invalidate(current)
        finishPendingClear()
    }

    /**
     * 返回 true 表示本次完成了清理。先落盘退出意图，删除成功后才撤销标记。
     * 若标记和删除都失败，仅本进程的 [clearRequested] 能阻止恢复，关闭前需重试。
     */
    private suspend fun finishPendingClear(): Boolean {
        val requested = clearRequested
        val cleared = storage {
            if (!requested && !clearPending) return@storage false
            // 标记所在目录可能无法写入，仍须尽力删除独立存储的凭据。
            try {
                if (requested) clearPending = true
            } finally {
                clear()
            }
            clearPending = false
            true
        }
        clearRequested = false
        return cleared
    }

    private fun activate(current: SessionScope, tokens: Tokens) {
        stopRenewal()
        active = tokens
        session.onAccessChecked(current, AccountAccess.Active, tokens.uid)
        renewal = scope.launch {
            // 通常提前 60 秒续期。短期令牌至少等半个有效期，最短等待 1 秒，避免连续刷新。
            val timeMillis =
                (tokens.expiresIn - 60).coerceAtLeast(tokens.expiresIn / 2).coerceAtLeast(1) * 1000
            delay(timeMillis.milliseconds)
            // 计时结束时可能正在切换账号。等待切换结果，令牌未被替换或清空时才发起续期。
            request?.join()
            if (active === tokens) refresh()
        }
    }

    private fun invalidate(current: SessionScope) {
        stopRenewal()
        session.onAccessChecked(current, AccountAccess.ReauthenticationRequired)
    }

    private fun stopRenewal() {
        renewal?.cancel()
        active = null
    }

    /** [checkingSession] 仅用于核验已有会话，临时故障时暂停该账号的同步，保留身份供重试。 */
    private fun submit(checkingSession: Boolean = false, action: suspend AuthApi.() -> Unit) {
        if (!lifetime.isActive || api == null || request?.isActive == true) return
        status.value = AccountOperation.Working
        request = scope.launch {
            lock.withLock {
                val result = try {
                    api.action()
                    AccountOperation.Idle
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: AuthRejected) {
                    AccountOperation.Rejected
                } catch (_: VaultFailure) {
                    AccountOperation.StorageError
                } catch (_: Exception) {
                    AccountOperation.Unavailable
                }
                // 退出可能已接管操作状态，取消的旧任务不能覆盖清理进度。
                ensureActive()
                // 尝试切换账号时网络失败，不中断原有会话的续期。
                if (checkingSession && result != AccountOperation.Idle && result != AccountOperation.Rejected) {
                    stopRenewal()
                    state.value?.scope?.let { session.onAccessChecked(it, AccountAccess.Pending) }
                }
                status.value = result
            }
        }
    }

    private suspend fun <T> storage(action: SessionVault.() -> T): T = withContext(io) {
        try {
            vault.action()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            throw VaultFailure()
        }
    }

    /** 释放任务和网络客户端，保留下次启动的恢复凭据。 */
    fun close() {
        stopRenewal()
        lifetime.cancel()
    }
}

private class VaultFailure : Exception()

internal fun accountStore(
    parent: CoroutineScope,
    environment: String,
    vault: SessionVault
): AccountStore {
    if (!validEnvironment(environment)) return AccountStore(parent, null, vault)
    val api = CloudBaseAuth(environment)
    return AccountStore(parent, api, vault, dispose = api::close)
}

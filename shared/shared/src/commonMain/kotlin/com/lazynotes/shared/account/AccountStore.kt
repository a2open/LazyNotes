package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.cloudbase.isValidEnvironmentId
import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.RoomSyncRepository
import com.lazynotes.shared.notes.push
import com.lazynotes.shared.notes.pull
import com.lazynotes.shared.profile.AccountExitCoordinator
import com.lazynotes.shared.profile.AccountExitService
import com.lazynotes.shared.profile.SimulatedAccountExitService
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds

/**
 * 最近一次认证/清理操作的进度与结果，与长期登录态 [AccountStore.state] 独立发布：
 * 例如已登录账号 A 时尝试切到账号 B 失败，操作为 [Rejected]，账号 A 仍可保持 [AccountAccess.Active]。
 * - [Unconfigured]：缺少有效云环境，应用按本地游客模式运行。
 * - [Working]：正在执行登录、刷新或清理。
 * - [Idle]：操作完成（游客态也可以处于 Idle）。
 * - [Rejected]：认证或账号状态被明确拒绝。
 * - [Unavailable]：网络或服务暂时不可用，保留本地凭据待重试。
 * - [StorageError]：本机安全存储临时不可读写（如设备锁定）。
 */
enum class AccountOperation { Unconfigured, Idle, Working, Rejected, Unavailable, StorageError }

/**
 * 应用级账号会话协调器，每个进程持有一个实例，主线程创建、调用及关闭。
 * 遵循本地优先原则：冷启动异步恢复且不阻塞游客界面，未配置环境时不访问网络与安全存储。
 * 登录可打断在途自动刷新，退出可打断在途认证；安全存储读写通过互斥锁串行化。
 */
class AccountStore internal constructor(
    parent: CoroutineScope,
    private val authApi: AuthApi?,
    private val vault: SessionVault,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
    exitService: AccountExitService = SimulatedAccountExitService,
    private val onClose: () -> Unit = {},
) {
    private enum class OperationKind { Refresh, Login, SignOut, Revoke }

    private val lifetime = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + lifetime)
    internal val session = AccountSession()
    private val _operation =
        MutableStateFlow(if (authApi == null) AccountOperation.Unconfigured else AccountOperation.Idle)

    /** 仅串行化安全存储读写，避免退出清理与已开始的写入并发，且不阻塞网络取消。 */
    private val vaultLock = Mutex()

    /** 正在执行的认证或清理任务及递增编号，防止被取消的旧任务回写状态。 */
    private var operationJob: Deferred<AccountOperation>? = null
    private var operationKind: OperationKind? = null
    private var operationSequence = 0L

    /** 每次激活会话都重新计时，退出、失效或关闭时取消。 */
    private var renewalJob: Job? = null

    /** 仅在内存中持有。续期任务按实例判断自己是否仍对应最新一批令牌。 */
    private var activeTokens: AuthTokens? = null

    private var accountSync: AccountSync? = null

    /** 主线程调用。重连、回前台和手动重试共用此入口；待核验时先恢复认证，已激活时唤醒推拉任务。 */
    fun requestSync() {
        if (state.value?.access == AccountAccess.Pending) refresh() else accountSync?.requestSync()
    }

    /** 每个应用级账号实例只绑定一次，关闭时随账号作用域取消。 */
    internal fun bindSync(client: CloudBaseClient, open: suspend (NoteSpace.Account) -> RoomSyncRepository) {
        check(accountSync == null)
        accountSync = AccountSync(
            session, open, { activeTokens }, client::push, ::revokeAfterSync, ::refresh,
            fetch = { tokens, cursor -> client.pull(tokens, cursor) },
        ).also { it.start(scope) }
    }

    /** 当前账号及访问权限。null 也可能表示冷启动尚未读完凭据，只有 Active 允许发起同步。 */
    val state = session.state

    /** 当前操作进度及可重试错误，不包含服务器原文或凭据。 */
    val operation = _operation.asStateFlow()

    init {
        // 等子任务全部结束再释放网络客户端，避免关闭时仍有请求在使用它。
        lifetime.invokeOnCompletion { onClose() }
        refresh()
    }

    /** 用邮箱和密码登录。可打断在途的自动刷新，验证账号并保存成功后才替换当前会话。 */
    fun login(email: String, password: String) {
        if (!lifetime.isActive || authApi == null) return
        if (operationJob?.isActive == true) {
            if (operationKind != OperationKind.Refresh) return
            operationJob?.cancel()
        }
        launchOperation(OperationKind.Login) { api ->
            val tokens = api.login(email, password)
            // 登录与刷新顺序相反：登录时原会话可能仍在生效，必须先核验新账号再落盘替换，避免新账号被拒覆盖旧凭据。
            try {
                api.verifyAccess(tokens)
            } catch (error: AuthRejectedException) {
                // 密码错误和其他账号核验失败不影响当前身份，当前账号被拒绝则必须停用。
                val currentScope = state.value?.scope
                if (currentScope?.userId == tokens.userId) revokeSession(currentScope)
                throw error
            }
            withVault { saveSession(tokens) }
            activateSession(session.start(tokens.userId, email = email), tokens)
        }
    }

    /** 冷启动、恢复联网或即将过期时调用。刷新令牌轮换后先持久化，再核对账号。 */
    fun refresh() {
        if (!lifetime.isActive || authApi == null || operationJob?.isActive == true) return
        launchOperation(OperationKind.Refresh) { api ->
            val previousState = state.value
            if (previousState?.access == AccountAccess.ReauthenticationRequired) {
                throw AuthRejectedException("Reauthentication required")
            }
            // 已在内存中持有有效令牌时直接续期，冷启动或断网重试时再从安全存储读取。
            val refreshToken: String
            val sessionScope: SessionScope
            val cachedTokens = activeTokens
            if (previousState != null && cachedTokens != null && cachedTokens.userId == previousState.userId) {
                sessionScope = previousState.scope
                refreshToken = cachedTokens.refreshToken
            } else {
                val stored = withVault { readSession() }
                if (stored == null) {
                    if (previousState == null) return@launchOperation
                    expireSession(previousState.scope)
                    throw AuthRejectedException("Stored credentials missing")
                }
                sessionScope = previousState?.scope ?: session.start(stored.userId)
                refreshToken = stored.refreshToken
            }
            try {
                val tokens = api.refresh(refreshToken)
                if (tokens.userId != sessionScope.userId) {
                    throw AuthRejectedException("Refreshed uid mismatch")
                }
                // 服务端轮换后旧令牌可能已失效。先保存新令牌，核验断网时才有凭据可重试。
                withVault { saveSession(tokens) }
                val email = api.verifyAccess(tokens)
                activateSession(sessionScope, tokens, email)
            } catch (error: AuthRejectedException) {
                revokeSession(sessionScope)
                throw error
            }
        }
    }

    /** 退出会让个人主页切回游客状态。由应用持有协调器，页面销毁后仍能完成凭据清理并保留重试结果。 */
    internal val exits = AccountExitCoordinator(scope, session.state, exitService, ::beginSignOut, ::expireSession)

    /** 立即移除内存身份，异步清理恢复凭据。清理失败时可再次调用。 */
    fun signOut() {
        beginSignOut()
    }

    // 普通退出和注销收尾共用同一个应用级任务，沿用登录、刷新互斥和结果发布逻辑。
    private fun beginSignOut(): Deferred<AccountOperation> {
        if (authApi == null || !lifetime.isActive) return CompletableDeferred(AccountOperation.Unconfigured)
        // 已有退出任务时共享同一结果，避免取消正在等待凭据写入的清理。
        if (operationKind == OperationKind.SignOut) operationJob?.takeIf { it.isActive }?.let { return it }
        operationJob?.cancel()
        state.value?.scope?.let { session.signOut(it) }
        cancelRenewal()
        return launchOperation(OperationKind.SignOut) { withVault { clear() } }
    }

    private suspend fun revokeSession(sessionScope: SessionScope) {
        expireSession(sessionScope)
        withVault { clear() }
    }

    // 失效会取消上传协程，凭据清理交给账号作用域。中断旧续期，防止它稍后写回凭据。
    private fun revokeAfterSync(owner: SessionScope) {
        if (operationKind == OperationKind.Refresh) operationJob?.cancel()
        expireSession(owner)
        scope.launch {
            // 登录其他账号时仍可能收到旧账号的拒绝。登录成功后不能清除新会话的凭据。
            if (operationKind == OperationKind.Login) operationJob?.join()
            if (state.value?.scope !== owner) return@launch
            launchOperation(OperationKind.Revoke) {
                withVault { clear() }
                throw AuthRejectedException()
            }
        }
    }

    private fun activateSession(sessionScope: SessionScope, tokens: AuthTokens, email: String? = null) {
        cancelRenewal()
        activeTokens = tokens
        session.onAccessChecked(sessionScope, AccountAccess.Active, tokens.userId, email)
        renewalJob = scope.launch {
            // 通常提前 60 秒续期。短期令牌至少等半个有效期，最短等待 1 秒，避免连续刷新。
            val delaySeconds = (tokens.expiresInSeconds - 60)
                .coerceAtLeast(tokens.expiresInSeconds / 2)
                .coerceAtLeast(1)
            delay(delaySeconds.seconds)
            // 计时结束时可能正在切换账号。等待切换结果，令牌未被替换或清空时才发起续期。
            operationJob?.join()
            if (activeTokens === tokens) refresh()
        }
    }

    private fun expireSession(sessionScope: SessionScope) {
        cancelRenewal()
        session.onAccessChecked(sessionScope, AccountAccess.ReauthenticationRequired)
    }

    private fun cancelRenewal() {
        renewalJob?.cancel()
        activeTokens = null
    }

    private fun launchOperation(kind: OperationKind, block: suspend (AuthApi) -> Unit): Deferred<AccountOperation> {
        val sequence = ++operationSequence
        operationKind = kind
        _operation.value = AccountOperation.Working
        // 主线程上协程可能立即执行并触发新的账号操作。先登记再启动，避免旧任务返回时覆盖新任务。
        val task = scope.async(start = CoroutineStart.LAZY) {
            val result = trySuspend { block(checkNotNull(authApi)) }.fold(
                onSuccess = { AccountOperation.Idle },
                onFailure = { error ->
                    when (error) {
                        is AuthRejectedException -> AccountOperation.Rejected
                        is VaultException -> AccountOperation.StorageError
                        else -> AccountOperation.Unavailable
                    }
                },
            )
            // 被登录或退出取代的旧任务不能覆盖最新操作状态。
            ensureActive()
            if (operationSequence != sequence) return@async result
            // 离线优先：刷新遇到断网或存储锁定时不踢用户下线、不删凭据，仅停续期并切回 Pending 暂停同步。
            if (kind == OperationKind.Refresh && result != AccountOperation.Idle && result != AccountOperation.Rejected) {
                cancelRenewal()
                state.value?.scope?.let { session.onAccessChecked(it, AccountAccess.Pending) }
            }
            _operation.value = result
            result
        }
        operationJob = task
        task.start()
        return task
    }

    private suspend fun <T> withVault(action: SessionVault.() -> T): T = vaultLock.withLock {
        withContext(ioDispatcher) {
            trySuspend { vault.action() }.getOrElse { throw VaultException(it) }
        }
    }

    /** 释放任务和网络客户端，保留下次启动的恢复凭据。 */
    fun close() {
        cancelRenewal()
        lifetime.cancel()
    }
}

private class VaultException(cause: Throwable) : Exception(cause)

internal fun buildAccountStore(
    parent: CoroutineScope,
    environment: String,
    vault: SessionVault,
    openSync: (suspend (NoteSpace.Account) -> RoomSyncRepository)? = null,
): AccountStore {
    if (!isValidEnvironmentId(environment)) return AccountStore(parent, null, vault)
    val client = CloudBaseClient(environment)
    return AccountStore(parent, CloudBaseAuth(client), vault, onClose = client::close).also {
        if (openSync != null) it.bindSync(client, openSync)
    }
}

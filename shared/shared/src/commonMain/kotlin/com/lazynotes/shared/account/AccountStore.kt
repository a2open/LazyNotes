package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.cloudbase.createCloudBaseHttpClient
import com.lazynotes.shared.cloudbase.isValidEnvironmentId
import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.sync.GuestMergeCoordinator
import com.lazynotes.shared.sync.RoomSyncRepository
import com.lazynotes.shared.sync.pull
import com.lazynotes.shared.sync.push
import com.lazynotes.shared.profile.AccountExitCoordinator
import com.lazynotes.shared.profile.AccountExitService
import com.lazynotes.shared.profile.AvatarFileStore
import com.lazynotes.shared.profile.CloudBaseProfileService
import com.lazynotes.shared.profile.ProfileInputRules
import com.lazynotes.shared.profile.ProfileService
import com.lazynotes.shared.profile.SimulatedProfileService
import com.lazynotes.shared.trySuspend
import io.ktor.client.HttpClient
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNHide
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * 最近一次认证/清理操作的进度与结果，仅供共享层内部协调与测试观察：
 * - [Unconfigured]：缺少有效云环境，应用按本地游客模式运行。
 * - [Working]：正在执行登录、刷新或清理。
 * - [Idle]：操作完成（游客态也可以处于 Idle）。
 * - [Rejected]：认证或账号状态被明确拒绝。
 * - [Unavailable]：网络或服务暂时不可用，保留本地凭据待重试。
 * - [StorageError]：本机安全存储临时不可读写（如设备锁定）。
 */
internal enum class AccountOperation { Unconfigured, Idle, Working, Rejected, Unavailable, StorageError }

/**
 * 应用级账号会话协调器，每个进程持有一个实例，主线程创建、调用及关闭。
 * 遵循本地优先原则：冷启动仅等本地读取，网络核验不阻塞导航，未配置环境时不访问网络与安全存储。
 * 登录可打断在途自动刷新，退出可打断在途认证；安全存储读写通过互斥锁串行化。
 */
@KNExportClass(exportAll = true)
class AccountStore internal constructor(
    parent: CoroutineScope,
    private val authApi: AuthApi?,
    private val vault: SessionVault,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    exitService: AccountExitService? = null,
    profileService: ProfileService? = null,
    openMerge: (suspend (AccountSession) -> GuestMergeCoordinator)? = null,
    internal val discardCachedAvatar: (String) -> Unit = {},
    securityClient: CloudBaseClient? = null,
    avatarFiles: AvatarFileStore? = null,
    profileStorage: ProfileSnapshotStorage = NoOpProfileSnapshotStorage,
    private val onClose: () -> Unit = {},
) {
    private enum class OperationKind { Refresh, Login, SignOut, Revoke }

    private val lifetime = SupervisorJob(parent.coroutineContext[Job])
    internal val scope = CoroutineScope(parent.coroutineContext + lifetime)
    internal val session = AccountSession()
    private val _operation =
        MutableStateFlow(if (authApi == null) AccountOperation.Unconfigured else AccountOperation.Idle)

    /** 仅串行化安全存储读写，避免退出清理与已开始的写入并发，且不阻塞网络取消。 */
    private val vaultLock = Mutex()

    /** 本地资料快照协调器：统一管理编解码与并发串行化。 */
    private val profileCache = ProfileCache(
        storage = profileStorage,
        ioDispatcher = ioDispatcher,
    )

    /** 正在执行的认证或清理任务及递增编号，防止被取消的旧任务回写状态。 */
    private var operationJob: Deferred<AccountOperation>? = null
    private var operationKind: OperationKind? = null
    private var operationSequence = 0L

    /** 每次激活会话都重新计时，退出、失效或关闭时取消。 */
    private var renewalJob: Job? = null

    /** 当前在途的远端个人资料回读任务及其基线，退出、切号或失效时取消。 */
    private var profileFetchJob: Job? = null
    private var profileFetchBaseline: ProfileBaseline? = null

    /** 仅在内存中持有。续期任务按实例判断自己是否仍对应最新一批令牌。 */
    private var activeTokens: AuthTokens? = null

    private var accountSync: AccountSync? = null

    /** 供个人主页与注册流程共用的资料服务：配置云环境时直连 `userProfile` 云函数，否则退回本地模拟实现。 */
    internal val profileService: ProfileService =
        profileService ?: if (securityClient != null && avatarFiles != null) {
            CloudBaseProfileService(
                client = securityClient,
                tokenFor = { uid ->
                    activeTokens?.takeIf {
                        state.value?.access == AccountAccess.Active &&
                            state.value?.userId == uid &&
                            it.userId == uid
                    }?.accessToken
                },
                files = avatarFiles,
                ioDispatcher = ioDispatcher,
                onRejected = { uid, usedToken ->
                    currentScopeForToken(uid, usedToken)?.let(::revokeAfterSync)
                },
                onAccessTokenExpired = { uid, usedToken ->
                    if (currentScopeForToken(uid, usedToken) != null) refresh()
                },
            )
        } else {
            SimulatedProfileService
        }

    private val mergeController = GuestMergeController(
        scope = scope,
        session = session,
        openMerge = openMerge,
        ioDispatcher = ioDispatcher,
        onMerged = ::requestNoteSync,
    )

    /** 是否已配置有效的云端认证环境；未配置时隐藏注册与登录入口并保持纯游客体验。 */
    val isConfigured: Boolean get() = authApi != null

    /** 登录后检测到本机游客笔记时发布的合并确认弹窗状态，空值表示无弹窗。 */
    @KNHide
    val guestMergeDialog: StateFlow<GuestMergeDialogState?> = mergeController.dialog

    /** 将确认事务读取的全部游客笔记迁入当前账号，提交后唤醒笔记同步。 */
    fun confirmGuestMerge() = mergeController.confirm()

    /** 暂不合并游客笔记，保持其留在本地游客空间。 */
    fun dismissGuestMerge() = mergeController.dismiss()

    /** 主线程调用。网络恢复、回到前台或个人主页手动同步时，唤醒笔记同步并刷新账号资料。 */
    fun requestSync() {
        val account = state.value
        requestNoteSync()
        // 恢复认证成功时由 activateSession 回读资料，避免在这里重复请求。
        if (account?.access == AccountAccess.Active) fetchRemoteProfile(account.scope)
    }

    /** 主线程调用。时间线重试和游客合并后唤醒笔记与标签推拉。待核验或存储解锁后先恢复认证。 */
    fun requestNoteSync() {
        val account = state.value
        // 只有恢复时读不到存储才可重读。退出清理失败时残留的凭据不能在回前台后重新登录。
        if (account?.access == AccountAccess.Pending ||
            (account == null && operationKind == OperationKind.Refresh &&
                operation.value == AccountOperation.StorageError)
        ) {
            refresh()
        } else if (account?.access == AccountAccess.Active) {
            accountSync?.requestSync()
        }
    }

    /** 每个应用级账号实例只绑定一次，关闭时随账号作用域取消。 */
    internal fun bindSync(
        client: CloudBaseClient,
        open: suspend (NoteSpace.Account) -> RoomSyncRepository
    ) {
        check(accountSync == null)
        accountSync = AccountSync(
            session, open, { activeTokens }, client::push, ::revokeAfterSync, ::refresh,
            fetch = { tokens, cursor -> client.pull(tokens, cursor) },
        ).also { it.start(scope) }
    }

    /** 当前账号及访问权限。null 也可能表示冷启动尚未读完凭据，只有 Active 允许发起同步。 */
    @KNHide
    val state = session.state

    /** 根导航订阅的本地会话快照。只在首次就绪或会话代次变化时更新。 */
    @KNHide
    val navigation = session.navigation

    /** 本地恢复已结束，网络刷新不阻塞导航，也不会在重试时重新遮挡页面。 */
    val isSessionReady: Boolean get() = navigation.value.isSessionReady

    /** 进入认证页前重新检查当前身份；未配置环境或注销清理已开始时不允许切换账号。 */
    fun canOpenAuth(): Boolean {
        if (!isConfigured || exits.dialogs.value.deletion != null) return false
        val current = state.value
        return current == null || current.access == AccountAccess.ReauthenticationRequired
    }

    /** 当前操作进度及可重试错误，不包含服务器原文或凭据。 */
    internal val operation = _operation.asStateFlow()

    init {
        // 等子任务全部结束再释放网络客户端，避免关闭时仍有请求在使用它。
        lifetime.invokeOnCompletion { onClose() }
        if (authApi == null) {
            session.publishNavigation()
        } else {
            profileCache.observe(scope, session.state)
            refresh()
        }
    }

    /** 交互式登录并等待结果；成功返回 null，失败返回可分类错误原因。 */
    internal suspend fun signInInteractive(email: String, password: String): AuthFailureReason? =
        runInteractiveAuth { api ->
            val newScope = performLogin(api, email, password)
            mergeController.checkAfterLogin(newScope)
        }

    /** 向未注册邮箱发送注册验证码；不影响当前登录态与后台续期。 */
    internal suspend fun sendRegistrationCode(email: String): Result<VerificationChallenge> {
        val api = authApi
            ?: return Result.failure(AuthActionException(AuthFailureReason.ServiceUnavailable))
        return trySuspend { api.sendSignupCode(email) }
    }

    /** 交互式注册：必要时先核销验证码换取 token，再建号、核验、落盘并安排初始资料与游客合并检查。 */
    internal suspend fun signUpInteractive(
        email: String,
        password: String,
        verificationId: String,
        code: String,
        cachedVerificationToken: String?,
        nickname: String?,
        avatarPath: String?,
        onTokenExchanged: (String) -> Unit,
        onAccountCreated: () -> Unit = {},
        onAvatarTransferred: () -> Unit = {},
    ): AuthFailureReason? {
        val normalizedEmail = AuthInputRules.normalizeEmail(email)
        val normalizedNickname = ProfileInputRules.normalizeNickname(nickname)
        val cleanAvatar = avatarPath?.trim()?.takeIf { it.isNotEmpty() }
        return runInteractiveAuth { api ->
            // 先核验验证码换取 verification_token，并立即回传缓存，避免注册重试时验证码失效。
            val token = cachedVerificationToken ?: api.verifyCode(verificationId, code)
                .also(onTokenExchanged)
            val tokens = api.signUp(normalizedEmail, password, token)
            // 建号成功后该 verification_token 已被消费，立即通知调用方清理缓存。
            onAccountCreated()
            val displayEmail = verifyAfterSignUp(api, tokens) ?: normalizedEmail
            val hasInitialProfile = normalizedNickname != null || cleanAvatar != null
            val newScope =
                completeLogin(tokens, displayEmail, fetchRemoteProfile = !hasInitialProfile) {
                    // 必须在 sessionKey 变更销毁 AuthStore 之前同步移交头像所有权，避免临时文件被提前回收。
                    if (cleanAvatar != null) onAvatarTransferred()
                }
            // 注册成功会触发 sessionKey 重建并销毁 AuthStore，因此资料写入与合并检查必须留在应用级作用域。
            schedulePostSignUp(newScope, normalizedNickname, cleanAvatar)
        }
    }

    private suspend fun runInteractiveAuth(block: suspend (AuthApi) -> Unit): AuthFailureReason? {
        if (!lifetime.isActive || authApi == null || !canStartInteractiveLogin()) {
            return AuthFailureReason.ServiceUnavailable
        }
        var failure: AuthFailureReason? = null
        val result = try {
            launchOperation(OperationKind.Login) { api ->
                try {
                    block(api)
                } catch (error: AuthActionException) {
                    failure = error.reason
                    throw error
                } catch (error: AuthRejectedException) {
                    failure = AuthFailureReason.AccountRejected
                    throw error
                }
            }.await()
        } catch (_: CancellationException) {
            // 若是调用方本身被取消则向上传播；若是应用级任务被其他操作取代取消则按服务暂不可用返回。
            currentCoroutineContext().ensureActive()
            return AuthFailureReason.ServiceUnavailable
        }
        return failure ?: result.toFailureReason()
    }

    private fun canStartInteractiveLogin(): Boolean {
        // 已激活登录态必须先退出回到游客，禁止不退出直接切换到其他账号。
        if (state.value?.access == AccountAccess.Active) return false
        if (operationJob?.isActive == true) {
            if (operationKind != OperationKind.Refresh) return false
            operationJob?.cancel()
        }
        return true
    }

    private suspend fun performLogin(api: AuthApi, email: String, password: String): SessionScope {
        val normalizedEmail = AuthInputRules.normalizeEmail(email)
        val tokens = try {
            api.login(normalizedEmail, password)
        } catch (error: AuthRejectedException) {
            throw AuthActionException(AuthFailureReason.InvalidCredentials, error.message, error)
        }
        // 必须先核验账号状态再落盘，避免被冻结/删除的账号写入恢复凭据。
        val displayEmail = api.verifyAccess(tokens) ?: normalizedEmail
        return completeLogin(tokens, displayEmail)
    }

    private suspend fun completeLogin(
        tokens: AuthTokens,
        displayEmail: String,
        fetchRemoteProfile: Boolean = true,
        beforeStart: () -> Unit = {},
    ): SessionScope {
        withVault { saveSession(tokens) }
        beforeStart()
        val newScope = session.start(tokens.userId, email = displayEmail)
        activateSession(newScope, tokens, displayEmail, fetchRemoteProfile = fetchRemoteProfile)
        return newScope
    }

    // 刚注册的账号在 DescribeUserList 可能存在亚秒级传播延迟，仅针对 REAUTHENTICATE 有限重试。
    private suspend fun verifyAfterSignUp(api: AuthApi, tokens: AuthTokens): String? {
        var attempt = 0
        while (true) {
            try {
                return api.verifyAccess(tokens)
            } catch (error: AuthRejectedException) {
                if (error.message != "Reauthentication required" || attempt >= 2) throw error
                attempt++
                delay(400.milliseconds)
            }
        }
    }

    private fun schedulePostSignUp(owner: SessionScope, nickname: String?, avatarPath: String?) {
        // 游客合并检查仅依赖本地库，立即触发，避免被资料/头像网络上传阻塞。
        mergeController.checkAfterLogin(owner)
        scope.launch {
            if (nickname != null) {
                val saved =
                    trySuspend { profileService.saveNickname(owner.userId, nickname) }.getOrNull()
                if (saved != null) session.publishNickname(owner, saved)
            }
            if (avatarPath != null) {
                val updated = trySuspend {
                    profileService.replaceAvatar(owner.userId, avatarPath, null)
                }.getOrNull()
                val published = updated != null && session.publishAvatar(owner, updated)
                if (!published) {
                    val leftover = updated ?: avatarPath
                    withContext(ioDispatcher) { trySuspend { discardCachedAvatar(leftover) } }
                }
            }
        }
    }

    private fun AccountOperation.toFailureReason(): AuthFailureReason? = when (this) {
        AccountOperation.Idle -> null
        AccountOperation.Rejected -> AuthFailureReason.AccountRejected
        AccountOperation.StorageError -> AuthFailureReason.StorageError
        AccountOperation.Unavailable, AccountOperation.Unconfigured, AccountOperation.Working ->
            AuthFailureReason.ServiceUnavailable
    }

    /** 冷启动、恢复联网或即将过期时调用。刷新令牌轮换后先持久化，再核对账号。 */
    internal fun refresh() {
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
                    if (previousState == null) {
                        // 清理因凭据自愈或异常中断可能遗留的孤儿资料快照。
                        profileCache.clear()
                        return@launchOperation
                    }
                    expireSession(previousState.scope)
                    profileCache.clear()
                    throw AuthRejectedException("Stored credentials missing")
                }
                sessionScope = previousState?.scope ?: run {
                    // 冷启动在联网前先回填本地资料快照，避免首页和个人主页短暂退回默认昵称和占位头像。
                    val cached = profileCache.read(stored.userId)
                    session.start(
                        userId = stored.userId,
                        email = cached?.email,
                        nickname = cached?.nickname,
                        avatarUrl = cached?.avatarUrl,
                    )
                }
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

    /** 每次请求都重新核对会话代次，禁止旧页面借用新账号令牌。 */
    private val security = AccountSecurity(securityClient) { owner ->
        activeTokens?.takeIf {
            state.value?.scope === owner && state.value?.access == AccountAccess.Active && it.userId == owner.userId
        }?.accessToken
    }

    /** 每次打开改密弹窗创建独立状态，关闭时由调用方释放。 */
    fun createChangePassword(): ChangePasswordStore =
        ChangePasswordStore(scope, security, state.value?.scope)

    /** 应用持有协调器，页面销毁后仍能完成凭据清理并保留重试结果。 */
    internal val exits = AccountExitCoordinator(
        scope, session.state, exitService ?: security, ::beginSignOut, ::expireSession,
    )

    /** 立即移除内存身份，异步清理恢复凭据。清理失败时可再次调用。 */
    internal fun signOut() {
        beginSignOut()
    }

    // 普通退出和注销收尾共用同一个应用级任务，沿用登录、刷新互斥和结果发布逻辑。
    private fun beginSignOut(): Deferred<AccountOperation> {
        if (authApi == null || !lifetime.isActive) return CompletableDeferred(AccountOperation.Unconfigured)
        // 已有退出任务时共享同一结果，避免取消正在等待凭据写入的清理。
        if (operationKind == OperationKind.SignOut) operationJob?.takeIf { it.isActive }
            ?.let { return it }
        operationJob?.cancel()
        val signedOutScope = state.value?.scope
        signedOutScope?.let { session.signOut(it) }
        cancelRenewal()
        return launchOperation(OperationKind.SignOut) {
            try {
                withVault { clear() }
            } finally {
                profileCache.clear()
            }
        }
    }

    private suspend fun revokeSession(sessionScope: SessionScope) {
        expireSession(sessionScope)
        try {
            withVault { clear() }
        } finally {
            profileCache.clear()
        }
    }

    // 失效会取消上传协程，凭据清理交给账号作用域。中断旧续期，防止它稍后写回凭据。
    private fun revokeAfterSync(owner: SessionScope) {
        if (state.value?.scope !== owner) return
        if (operationKind == OperationKind.Refresh) operationJob?.cancel()
        expireSession(owner)
        launchOperation(OperationKind.Revoke) {
            try {
                withVault { clear() }
            } finally {
                profileCache.clear()
            }
            throw AuthRejectedException()
        }
    }

    private fun activateSession(
        sessionScope: SessionScope,
        tokens: AuthTokens,
        email: String? = null,
        fetchRemoteProfile: Boolean = true,
    ) {
        cancelRenewal()
        activeTokens = tokens
        session.onAccessChecked(sessionScope, AccountAccess.Active, tokens.userId, email)
        if (fetchRemoteProfile) fetchRemoteProfile(sessionScope)
        renewalJob = scope.launch {
            // 通常提前 60 秒续期。短期令牌至少等半个有效期，最短等待 1 秒，避免连续刷新。
            val delaySeconds = (tokens.expiresInSeconds - 60)
                .coerceAtLeast(tokens.expiresInSeconds / 2)
                .coerceAtLeast(1)
            delay(delaySeconds.seconds)
            if (activeTokens === tokens) refresh()
        }
    }

    private fun currentScopeForToken(uid: String, usedToken: String): SessionScope? {
        val current = state.value ?: return null
        if (current.access != AccountAccess.Active || current.userId != uid) return null
        return current.scope.takeIf { activeTokens?.accessToken == usedToken }
    }

    private fun fetchRemoteProfile(owner: SessionScope) {
        if (!lifetime.isActive) return
        val baseline = session.captureProfileBaseline(owner) ?: return
        if (profileFetchJob?.isActive == true) {
            if (profileFetchBaseline == baseline) return
            profileFetchJob?.cancel()
        }
        profileFetchBaseline = baseline
        profileFetchJob = scope.launch {
            val remote = trySuspend { profileService.fetchProfile(owner.userId) }.getOrNull()
                ?: return@launch
            val result = session.applyRemoteProfile(baseline, remote.nickname, remote.avatar)
            result.replacedAvatarPath?.let { oldPath ->
                withContext(ioDispatcher) { trySuspend { discardCachedAvatar(oldPath) } }
            }
        }
    }

    private fun expireSession(sessionScope: SessionScope) {
        cancelRenewal()
        session.onAccessChecked(sessionScope, AccountAccess.ReauthenticationRequired)
    }

    private fun cancelRenewal() {
        renewalJob?.cancel()
        profileFetchJob?.cancel()
        profileFetchBaseline = null
        activeTokens = null
    }

    private fun launchOperation(
        kind: OperationKind,
        block: suspend (AuthApi) -> Unit
    ): Deferred<AccountOperation> {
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
                        is AuthActionException -> when (error.reason) {
                            AuthFailureReason.InvalidCredentials,
                            AuthFailureReason.AccountRejected,
                                -> AccountOperation.Rejected

                            AuthFailureReason.StorageError -> AccountOperation.StorageError
                            else -> AccountOperation.Unavailable
                        }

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
            // 有凭据时 start 已在联网前发布账号。无凭据、读取失败或启动任务被替换时也必须结束占位。
            if (!isSessionReady) session.publishNavigation()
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
    openMerge: (suspend (AccountSession) -> GuestMergeCoordinator)? = null,
    discardCachedAvatar: (String) -> Unit = {},
    avatarFiles: AvatarFileStore? = null,
    profileStorage: ProfileSnapshotStorage = NoOpProfileSnapshotStorage,
    deviceId: (suspend () -> String)? = null,
    clientFactory: () -> HttpClient = ::createCloudBaseHttpClient,
): AccountStore {
    if (!isValidEnvironmentId(environment)) {
        return AccountStore(
            parent = parent,
            authApi = null,
            vault = vault,
            openMerge = openMerge,
            discardCachedAvatar = discardCachedAvatar,
        )
    }
    val client = CloudBaseClient(environment, deviceId, clientFactory)
    return AccountStore(
        parent = parent,
        authApi = CloudBaseAuth(client),
        vault = vault,
        openMerge = openMerge,
        discardCachedAvatar = discardCachedAvatar,
        securityClient = client,
        avatarFiles = avatarFiles,
        profileStorage = profileStorage,
        onClose = client::close,
    ).also {
        if (openSync != null) it.bindSync(client, openSync)
    }
}

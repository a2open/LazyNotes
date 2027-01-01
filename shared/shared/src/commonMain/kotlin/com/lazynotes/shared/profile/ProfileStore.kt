package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.account.AccountState
import com.lazynotes.shared.account.SessionScope
import com.lazynotes.shared.notes.ProfileStatsRepository
import com.lazynotes.shared.sync.SyncPhase
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/**
 * 个人主页状态机，页面独占一个实例。
 * 平台需在主线程创建、调用并关闭；页面销毁时必须调用 [close]。
 * 统计订阅当前 Room 空间，账号资料与会话变化通过 [session] 同步，手动同步仅发出事件。
 */
@KNExportClass
class ProfileStore internal constructor(
    parent: CoroutineScope,
    private val statsRepository: suspend () -> ProfileStatsRepository,
    private val session: AccountSession?,
    private val service: ProfileService = SimulatedProfileService,
    private val exitCoordinator: AccountExitCoordinator? = null,
    private val onClearLocalAccountData: suspend (userId: String) -> Unit = {},
    private val discardCachedAvatar: (String) -> Unit = {},
    private val onRequestSync: () -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val subscribeStats: Boolean = true,
) {
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])

    /** 鸿蒙统计订阅随个人主页会话一起关闭。 */
    internal val scope = CoroutineScope(parent.coroutineContext + lifetime)

    private val mutable = MutableStateFlow(ProfileState())

    /** 只读个人主页状态流；[close] 不会结束该流，调用方离开页面时需取消收集任务。 */
    val state: StateFlow<ProfileState> = mutable.asStateFlow()

    /** 当前最新不可变快照。 */
    @KNExportField
    val snapshot: ProfileState get() = mutable.value

    private var statsSource: ProfileStatsRepository? = null
    private var statsJob: Job? = null
    private var nicknameJob: Job? = null
    private var avatarJob: Job? = null

    /** 记录最近一次同步到页面的会话代次，用于识别切换账号/退出并忽略旧会话迟到响应。 */
    private var activeScope: SessionScope? = session?.state?.value?.scope

    init {
        // 已登录时首轮统计只订阅一次，避免账号初值触发额外重试；子页面可跳过统计订阅。
        observeAccount()
        if (subscribeStats) observeStats()
        exitCoordinator?.dialogs?.onEach(::applyDialogs)?.launchIn(scope)
    }

    /** 关闭未提交的表单，已确认的退出和注销由应用继续执行。 */
    @KNExportFunction
    fun close() {
        exitCoordinator?.leavePage()
        lifetime.cancel()
    }

    // 两端共用协调器的判断。即使账号已切回游客，也要能从主页继续未完成的本机清理。
    private fun applyDialogs(dialogs: ExitDialogs) {
        publish(
            snapshot.copy(
                signOutDialog = dialogs.signOut,
                deleteAccountDialog = dialogs.deletion.takeUnless { dialogs.postponed },
                deletionPostponed = dialogs.postponed,
            ),
        )
    }

    private fun publish(next: ProfileState) {
        if (!lifetime.isActive) return
        mutable.value = next
    }

    private fun observeAccount() {
        val current = session ?: return
        combine(current.state, current.sync) { account, progress ->
            account to progress?.takeIf { it.first === account?.scope }?.second
        }.onEach { (account, phase) -> applyAccount(account, phase) }.launchIn(scope)
    }

    private fun applyAccount(account: AccountState?, phase: SyncPhase?) {
        val nextScope = account?.scope
        val scopeChanged = nextScope !== activeScope
        val active = account?.access == AccountAccess.Active
        val resetEditing = scopeChanged || !active
        if (resetEditing) {
            // 切号、退出或会话失去 Active 权限时取消在途资料修改，防止旧响应覆盖新身份或非活跃态。
            nicknameJob?.cancel()
            avatarJob?.cancel()
        }
        if (scopeChanged) activeScope = nextScope
        val old = snapshot
        val syncStatus = when {
            account == null -> ProfileSyncStatus.Idle
            account.access == AccountAccess.ReauthenticationRequired -> ProfileSyncStatus.ReauthenticationRequired
            !active -> ProfileSyncStatus.Offline
            phase == SyncPhase.Running -> ProfileSyncStatus.Syncing
            phase == SyncPhase.Failed -> ProfileSyncStatus.Failed
            phase == SyncPhase.ContentRejected -> ProfileSyncStatus.ContentRejected
            phase == SyncPhase.Conflict -> ProfileSyncStatus.Conflict
            else -> ProfileSyncStatus.Idle
        }
        publish(
            old.copy(
                identity = account.toProfileIdentity(),
                accountActive = active,
                syncStatus = syncStatus,
                nicknameDraft = if (resetEditing) null else old.nicknameDraft,
                savingNickname = if (resetEditing) false else old.savingNickname,
                uploadingAvatar = if (resetEditing) false else old.uploadingAvatar,
                error = when {
                    scopeChanged || account == null -> old.error?.takeIf { it == ProfileError.StatsReadFailed }
                    resetEditing -> old.error.withoutNicknameError()
                    else -> old.error
                },
            ),
        )
    }

    private fun observeStats() {
        statsJob?.cancel()
        statsJob = flow {
            val repo = statsSource ?: statsRepository().also { statsSource = it }
            emitAll(repo.observeCounts())
        }
            .catch {
                val old = snapshot
                val failed = old.stats.copy(loading = false, readFailed = true)
                publish(
                    old.copy(
                        stats = failed,
                        error = if (old.nicknameDraft == null) ProfileError.StatsReadFailed else old.error,
                    ),
                )
            }
            .onEach { counts ->
                val stats = ProfileStats(counts.noteCount, counts.tagCount, loading = false)
                publish(snapshot.copy(stats = stats))
            }
            .launchIn(scope)
    }

    /** 统计失败后重新订阅，重试期间仅显示加载状态，保留上次的计数。 */
    @KNExportFunction
    fun retryStats() {
        val old = snapshot
        if (!subscribeStats || !lifetime.isActive || !old.stats.readFailed) return
        // 先退出失败态，避免重复重试，并保留其他操作产生的错误。
        publish(
            old.copy(
                stats = old.stats.copy(loading = true, readFailed = false),
                error = old.error.takeUnless { it == ProfileError.StatsReadFailed },
            ),
        )
        observeStats()
    }

    /** 打开昵称编辑弹层，带入当前已保存的自定义昵称（未设置时为空串）。 */
    @KNExportFunction
    fun openNicknameEditor() {
        val old = snapshot
        if (!old.canEditProfile) return
        publish(
            old.copy(
                nicknameDraft = old.identity.customNickname.orEmpty(),
                error = old.error.withoutNicknameError(),
            ),
        )
    }

    /** 更新昵称编辑框内容，并即时校验字数上限。 */
    @KNExportFunction
    fun updateNicknameDraft(input: String) {
        val old = snapshot
        if (old.nicknameDraft == null || old.savingNickname) return
        val error = if (ProfileInputRules.isNicknameValid(input)) {
            old.error.withoutNicknameError()
        } else ProfileError.NicknameTooLong
        publish(old.copy(nicknameDraft = input, error = error))
    }

    /** 取消昵称编辑并关闭弹层，不修改已保存昵称。 */
    @KNExportFunction
    fun dismissNicknameEditor() {
        val old = snapshot
        if (old.savingNickname) return
        publish(old.copy(nicknameDraft = null, error = old.error.withoutNicknameError()))
    }

    /** 保存昵称修改；空白或清空会恢复默认标题与称呼，失败时保留弹层与输入。 */
    @KNExportFunction
    fun saveNickname() {
        val old = snapshot
        val draft = old.nicknameDraft ?: return
        val account = session ?: return
        val targetScope = activeScope ?: return
        if (!lifetime.isActive || !old.accountActive || old.savingNickname) return
        if (!ProfileInputRules.isNicknameValid(draft)) {
            publish(old.copy(error = ProfileError.NicknameTooLong))
            return
        }
        val normalized = ProfileInputRules.normalizeNickname(draft)
        publish(old.copy(savingNickname = true, error = old.error.withoutNicknameError()))
        nicknameJob = scope.launch {
            val saved = trySuspend { service.saveNickname(targetScope.userId, normalized) }
                .getOrElse {
                    if (activeScope === targetScope && snapshot.accountActive) {
                        publish(
                            snapshot.copy(
                                savingNickname = false,
                                error = ProfileError.NicknameSaveFailed
                            )
                        )
                    }
                    return@launch
                }
            if (activeScope !== targetScope || !account.publishNickname(
                    targetScope,
                    saved
                )
            ) return@launch
            publish(
                snapshot.copy(
                    nicknameDraft = null,
                    savingNickname = false,
                    error = snapshot.error.withoutNicknameError()
                )
            )
        }
    }

    /** 替换头像；上传失败时保留旧头像并给出错误提示。 */
    @KNExportFunction
    fun replaceAvatar(sourcePath: String) {
        val old = snapshot
        val account = session ?: return
        val targetScope = activeScope ?: return
        if (!lifetime.isActive || !old.canEditProfile) return
        val previousUrl = old.identity.avatarPath
        publish(old.copy(uploadingAvatar = true, error = null))
        avatarJob = scope.launch {
            var published = false
            try {
                val updatedUrl = trySuspend {
                    service.replaceAvatar(
                        targetScope.userId,
                        sourcePath,
                        previousUrl
                    )
                }
                    .getOrElse {
                        if (activeScope === targetScope && snapshot.accountActive) {
                            // 头像替换失败时必须保留原头像地址不变。
                            publish(
                                snapshot.copy(
                                    uploadingAvatar = false,
                                    error = ProfileError.AvatarUploadFailed
                                )
                            )
                        }
                        return@launch
                    }
                if (activeScope !== targetScope || !account.publishAvatar(
                        targetScope,
                        updatedUrl
                    )
                ) return@launch
                published = true
                publish(snapshot.copy(uploadingAvatar = false, error = null))
                // 会话确认新地址后才回收旧文件，先发布状态让页面恢复操作。
                if (previousUrl != null && previousUrl != updatedUrl) discardAvatar(previousUrl)
            } finally {
                if (!published && sourcePath.isNotBlank() && sourcePath != previousUrl) {
                    discardAvatar(sourcePath)
                }
            }
        }
    }

    /** 手动同步只向上游发出同步请求事件，离线待核验态允许触发重连，仅失效会话提示重新登录。 */
    @KNExportFunction
    fun requestManualSync() {
        val old = snapshot
        if (!lifetime.isActive || !old.identity.signedIn) return
        if (old.syncStatus == ProfileSyncStatus.Syncing) return
        if (old.syncStatus == ProfileSyncStatus.ReauthenticationRequired) {
            publish(old.copy(error = ProfileError.SyncUnavailable))
            return
        }
        publish(old.copy(error = null))
        onRequestSync()
    }

    /** 清除一次性提示错误。 */
    fun dismissError() {
        if (snapshot.error == null) return
        publish(snapshot.copy(error = null))
    }

    // 用户输入需要立即回显，异步结果由 dialogs 订阅更新。
    private inline fun exitAction(action: AccountExitCoordinator.() -> Unit) {
        val coordinator = exitCoordinator ?: return
        if (!lifetime.isActive) return
        coordinator.action()
        applyDialogs(coordinator.dialogs.value)
    }

    /** 打开退出登录确认弹窗，保留账号及未同步数据。 */
    @KNExportFunction
    fun requestSignOut() {
        if (!snapshot.savingNickname && !snapshot.uploadingAvatar) exitAction { requestSignOut() }
    }

    /** 关闭退出提示。 */
    @KNExportFunction
    fun dismissSignOutDialog() = exitAction { dismissSignOutDialog() }

    /** 确认退出或重试清理凭据。 */
    @KNExportFunction
    fun confirmSignOut() = exitAction { confirmSignOut() }

    /** 打开注销说明或重新展示暂时收起的清理任务。 */
    @KNExportFunction
    fun requestDeleteAccount() {
        if (!snapshot.savingNickname && !snapshot.uploadingAvatar) exitAction { requestDeleteAccount() }
    }

    /** 冻结前取消注销，冻结后仅收起提示。 */
    @KNExportFunction
    fun dismissDeleteAccountDialog() = exitAction { dismissDeleteAccountDialog() }

    /** 向账号邮箱发送或重发验证码。 */
    @KNExportFunction
    fun sendDeleteCode() = exitAction { sendDeleteCode() }

    /** 更新注销验证码。 */
    @KNExportFunction
    fun updateDeleteCode(input: String) = exitAction { updateDeleteCode(input) }

    /** 确认注销或续跑尚未完成的清理。 */
    @KNExportFunction
    fun confirmDeleteAccount() = exitAction {
        confirmDeleteAccount(onClearLocalAccountData, discardCachedAvatar, ioDispatcher)
    }

    // 出栈会取消页面作用域，上传任务在 finally 中仍须回收未发布的文件。
    private suspend fun discardAvatar(path: String) {
        withContext(NonCancellable + ioDispatcher) {
            try {
                discardCachedAvatar(path)
            } catch (_: Exception) {
            }
        }
    }

    private fun ProfileError?.withoutNicknameError(): ProfileError? =
        takeUnless { it == ProfileError.NicknameTooLong || it == ProfileError.NicknameSaveFailed }
}

/** 时间线与个人主页只展示同一账号会话已确认的资料。 */
internal fun AccountState?.toProfileIdentity() = ProfileIdentity(
    signedIn = this != null,
    email = this?.email,
    customNickname = this?.nickname,
    avatarPath = this?.avatarUrl,
)

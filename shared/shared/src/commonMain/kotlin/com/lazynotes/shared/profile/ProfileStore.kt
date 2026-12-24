package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.account.AccountState
import com.lazynotes.shared.account.SessionScope
import com.lazynotes.shared.notes.ProfileStatsRepository
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * 个人主页状态机，页面独占一个实例。
 * 平台需在主线程创建、调用并关闭；页面销毁时必须调用 [close]。
 * 统计订阅当前 Room 空间，账号资料与会话变化通过 [session] 同步，手动同步仅发出事件。
 */
class ProfileStore internal constructor(
    parent: CoroutineScope,
    private val statsRepository: suspend () -> ProfileStatsRepository,
    private val session: AccountSession?,
    private val service: ProfileService = SimulatedProfileService,
    private val discardCachedAvatar: (String) -> Unit = {},
    private val onRequestSync: () -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + lifetime)
    private val mutable = MutableStateFlow(ProfileState())

    /** 只读个人主页状态流；[close] 不会结束该流，调用方离开页面时需取消收集任务。 */
    val state: StateFlow<ProfileState> = mutable.asStateFlow()

    /** 当前最新不可变快照。 */
    val snapshot: ProfileState get() = mutable.value

    private var statsSource: ProfileStatsRepository? = null
    private var statsJob: Job? = null
    private var nicknameJob: Job? = null
    private var avatarJob: Job? = null

    /** 记录最近一次同步到页面的会话代次，用于识别切换账号/退出并忽略旧会话迟到响应。 */
    private var activeScope: SessionScope? = null

    init {
        observeAccount()
        observeStats()
    }

    /** 释放统计订阅与在途资料修改任务；关闭后不可复用。 */
    fun close() = lifetime.cancel()

    private fun publish(next: ProfileState) {
        if (!lifetime.isActive) return
        mutable.value = next
    }

    private fun observeAccount() {
        session?.state
            ?.onEach(::applyAccount)
            ?.launchIn(scope)
    }

    private fun applyAccount(account: AccountState?) {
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
            else -> if (scopeChanged) ProfileSyncStatus.Idle else old.syncStatus
        }
        publish(
            old.copy(
                identity = ProfileIdentity(
                    signedIn = account != null,
                    email = account?.email,
                    customNickname = account?.nickname,
                    avatarPath = account?.avatarUrl,
                ),
                accountActive = active,
                syncStatus = syncStatus,
                failedSyncCount = if (scopeChanged || account == null) 0 else old.failedSyncCount,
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
                val old = snapshot
                publish(
                    old.copy(
                        stats = ProfileStats(counts.noteCount, counts.tagCount, loading = false),
                        error = old.error.takeUnless { it == ProfileError.StatsReadFailed },
                    ),
                )
            }
            .launchIn(scope)
    }

    /** 仅在统计读取失败且未在加载时重新订阅当前空间统计。 */
    fun retryStats() {
        val stats = snapshot.stats
        if (!lifetime.isActive || !stats.readFailed || stats.loading) return
        publish(snapshot.copy(stats = stats.copy(loading = true)))
        observeStats()
    }

    /** 打开昵称编辑弹层，带入当前已保存的自定义昵称（未设置时为空串）。 */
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
    fun updateNicknameDraft(input: String) {
        val old = snapshot
        if (old.nicknameDraft == null || old.savingNickname) return
        val error = if (ProfileInputRules.isNicknameValid(input)) {
            old.error.withoutNicknameError()
        } else ProfileError.NicknameTooLong
        publish(old.copy(nicknameDraft = input, error = error))
    }

    /** 取消昵称编辑并关闭弹层，不修改已保存昵称。 */
    fun dismissNicknameEditor() {
        val old = snapshot
        if (old.savingNickname) return
        publish(old.copy(nicknameDraft = null, error = old.error.withoutNicknameError()))
    }

    /** 保存昵称修改；空白或清空会恢复默认标题与称呼，失败时保留弹层与输入。 */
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
                        publish(snapshot.copy(savingNickname = false, error = ProfileError.NicknameSaveFailed))
                    }
                    return@launch
                }
            if (activeScope !== targetScope || !account.publishNickname(targetScope, saved)) return@launch
            publish(snapshot.copy(nicknameDraft = null, savingNickname = false, error = snapshot.error.withoutNicknameError()))
        }
    }

    /** 替换头像；上传失败时保留旧头像并给出错误提示。 */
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
                val updatedUrl = trySuspend { service.replaceAvatar(targetScope.userId, sourcePath, previousUrl) }
                    .getOrElse {
                        if (activeScope === targetScope && snapshot.accountActive) {
                            // 头像替换失败时必须保留原头像地址不变。
                            publish(snapshot.copy(uploadingAvatar = false, error = ProfileError.AvatarUploadFailed))
                        }
                        return@launch
                    }
                if (activeScope !== targetScope || !account.publishAvatar(targetScope, updatedUrl)) return@launch
                published = true
                // 会话确认新地址后再回收旧缩略图，缓存清理不阻塞页面更新。
                if (previousUrl != null && previousUrl != updatedUrl) discardAvatarAsync(previousUrl)
                publish(snapshot.copy(uploadingAvatar = false, error = null))
            } finally {
                if (!published && sourcePath.isNotBlank() && sourcePath != previousUrl) {
                    discardAvatarAsync(sourcePath)
                }
            }
        }
    }

    /** 手动同步只向上游发出同步请求事件，不在个人主页耦合同步执行细节。 */
    fun requestManualSync() {
        val old = snapshot
        if (!lifetime.isActive || !old.identity.signedIn) return
        if (!old.accountActive || old.syncStatus == ProfileSyncStatus.Offline || old.syncStatus == ProfileSyncStatus.ReauthenticationRequired) {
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

    private fun discardAvatarAsync(path: String) {
        scope.launch(ioDispatcher) {
            try {
                discardCachedAvatar(path)
            } catch (_: Exception) {
            }
        }
    }

    private fun ProfileError?.withoutNicknameError(): ProfileError? =
        takeUnless { it == ProfileError.NicknameTooLong || it == ProfileError.NicknameSaveFailed }
}

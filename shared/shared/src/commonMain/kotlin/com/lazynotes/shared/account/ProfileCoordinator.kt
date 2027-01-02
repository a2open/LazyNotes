package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.profile.AvatarFileStore
import com.lazynotes.shared.profile.CloudBaseProfileService
import com.lazynotes.shared.profile.ProfileService
import com.lazynotes.shared.profile.SimulatedProfileService
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用级个人资料协调器：独立承担本地资料快照缓存、远端资料回读与注册后初始资料上传，
 * 仅通过 [ActiveTokenProvider] 获取当前活跃令牌，避免在 [AccountStore] 中混杂资料业务细节。
 */
internal class ProfileCoordinator(
    private val scope: CoroutineScope,
    private val session: AccountSession,
    private val tokens: ActiveTokenProvider,
    private val ioDispatcher: CoroutineDispatcher,
    private val discardCachedAvatar: (String) -> Unit,
    profileService: ProfileService? = null,
    securityClient: CloudBaseClient? = null,
    avatarFiles: AvatarFileStore? = null,
    profileStorage: ProfileSnapshotStorage = NoOpProfileSnapshotStorage,
) {
    private val cache = ProfileCache(
        storage = profileStorage,
        ioDispatcher = ioDispatcher,
    )

    /** 当前在途的远端个人资料回读任务及其基线，退出、切号或失效时取消。 */
    private var fetchJob: Job? = null
    private var fetchBaseline: ProfileBaseline? = null

    /** 供个人主页与注册流程共用的资料服务：配置云环境时直连 `userProfile` 云函数，否则退回本地模拟实现。 */
    val service: ProfileService =
        profileService ?: if (securityClient != null && avatarFiles != null) {
            CloudBaseProfileService(
                client = securityClient,
                tokenFor = tokens::accessTokenForUser,
                files = avatarFiles,
                ioDispatcher = ioDispatcher,
                onRejected = tokens::onSessionRejected,
                onAccessTokenExpired = tokens::onAccessTokenExpired,
            )
        } else {
            SimulatedProfileService
        }

    /** 开始将活跃会话的资料变更同步到本地快照。 */
    fun startObservingCache() {
        cache.observe(scope, session.state)
    }

    /** 读取指定用户的本地资料快照，用于冷启动联网前回填展示。 */
    suspend fun readCached(userId: String): CachedProfile? = cache.read(userId)

    /** 清理本地资料快照，退出、凭据丢失或失效时调用。 */
    suspend fun clearCache() = cache.clear()

    /** 拉取远端最新资料并按基线回写会话，替换旧头像时回收临时缓存文件。 */
    fun fetchRemote(owner: SessionScope) {
        if (!scope.isActive) return
        val baseline = session.captureProfileBaseline(owner) ?: return
        if (fetchJob?.isActive == true) {
            if (fetchBaseline == baseline) return
            fetchJob?.cancel()
        }
        fetchBaseline = baseline
        fetchJob = scope.launch {
            val remote = trySuspend { service.fetchProfile(owner.userId) }.getOrNull()
                ?: return@launch
            val result = session.applyRemoteProfile(baseline, remote.nickname, remote.avatar)
            result.replacedAvatarPath?.let { oldPath ->
                withContext(ioDispatcher) { trySuspend { discardCachedAvatar(oldPath) } }
            }
        }
    }

    /** 注册成功后在应用级作用域异步保存初始昵称与头像，不受注册页销毁影响。 */
    fun uploadInitialProfile(owner: SessionScope, nickname: String?, avatarPath: String?) {
        if (nickname == null && avatarPath == null) return
        scope.launch {
            if (nickname != null) {
                val saved =
                    trySuspend { service.saveNickname(owner.userId, nickname) }.getOrNull()
                if (saved != null) session.publishNickname(owner, saved)
            }
            if (avatarPath != null) {
                val updated = trySuspend {
                    service.replaceAvatar(owner.userId, avatarPath, null)
                }.getOrNull()
                val published = updated != null && session.publishAvatar(owner, updated)
                if (!published) {
                    val leftover = updated ?: avatarPath
                    withContext(ioDispatcher) { trySuspend { discardCachedAvatar(leftover) } }
                }
            }
        }
    }

    /** 取消在途的远端资料回读，退出、失效或关闭时调用。 */
    fun cancelFetch() {
        fetchJob?.cancel()
        fetchBaseline = null
    }
}

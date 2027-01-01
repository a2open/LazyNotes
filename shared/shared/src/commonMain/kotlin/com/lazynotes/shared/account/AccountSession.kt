package com.lazynotes.shared.account

import com.lazynotes.shared.profile.ProfileInputRules
import com.lazynotes.shared.profile.RemoteAvatar
import com.lazynotes.shared.sync.SyncPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.cpf.kotlin.akinterop.annotation.KNExportClass

/**
 * 会话代次令牌：登录成功或冷启动恢复时创建，续期沿用。
 * 故意使用普通类按对象引用（===）比较，而非按 UID 值比较，
 * 防止同一 UID 退出后重新登录时，旧会话发出的迟到响应覆盖新会话状态。
 */
internal class SessionScope(val userId: String) {
    /** 仅注销冻结后用于续跑，不持久化、不对页面公开。 */
    internal var cleanupToken: String? = null

    val key = kotlin.uuid.Uuid.random().toString()

    init {
        require(userId.isNotBlank())
    }
}

/** 发起远端资料拉取时的本地字段修订快照，按字段隔离迟到回读与本地提交。 */
internal data class ProfileBaseline(
    val scope: SessionScope,
    val nicknameRevision: Long,
    val avatarRevision: Long,
)

/** 应用远端资料回读的结果；[replacedAvatarPath] 非空时供调用方按需回收旧本地缓存。 */
internal data class RemoteProfileApplyResult(
    val applied: Boolean,
    val replacedAvatarPath: String? = null,
)

/**
 * 同步权限三态。CloudBase 账号在服务端删除或冻结后，旧访问令牌过期前仍可能通过鉴权，
 * 因此不能仅凭本地令牌放行同步，必须结合服务端实时核验划分状态：
 * - [Pending]：保留本地身份但暂停同步，等待服务端核验（冷启动、断网等）。
 * - [Active]：服务端核验通过且 UID 一致，允许同步。
 * - [ReauthenticationRequired]：会话已被明确拒绝，刷新无法恢复，必须重新登录。
 */
enum class AccountAccess { Pending, Active, ReauthenticationRequired }

/**
 * 只发布业务状态，访问令牌和刷新令牌不进入页面状态。
 * @property access 当前会话的同步权限，建立会话时默认待验证。
 * @property nickname 最近一次接受的自定义昵称，尚未加载、跳过或清空时为 null。
 * @property email 当前账号的登录邮箱，仅用于身份信息展示，不替代 [userId]。
 * @property avatarUrl 当前生效的头像来源（远端 HTTPS 签名链接或本地临时文件路径），未设置时为 null。
 */
@ConsistentCopyVisibility
data class AccountState internal constructor(
    internal val scope: SessionScope,
    val access: AccountAccess = AccountAccess.Pending,
    val nickname: String? = null,
    val email: String? = null,
    val avatarUrl: String? = null,
) {
    /** 仅会话切换时改变，用于销毁旧页面、草稿和订阅。 */
    val sessionKey: String get() = scope.key

    /** 当前空间的稳定标识，不能用邮箱替代。 */
    val userId: String get() = scope.userId

    /** 首页顶栏标题：未设置自定义昵称时显示「懒人笔记」，主动填写「懒人」则显示「懒人」。 */
    val timelineTitle: String get() = ProfileInputRules.timelineTitle(true, nickname)

    /** 个人主页主名称：未设置自定义昵称时显示默认称呼「懒人」。 */
    val displayName: String get() = ProfileInputRules.profileDisplayName(true, nickname)
}

/**
 * 根导航只观察本地恢复结果与会话代次，网络核验和资料变化不会触发导航重建。
 * @property isSessionReady 本机凭据读取已结束或无需读取，不表示已获准访问云端。
 * @property sessionKey 就绪后为空表示游客，非空表示当前账号会话代次。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class SessionNavigationState internal constructor(
    val isSessionReady: Boolean,
    val sessionKey: String?,
)

/** null 表示游客或尚在读取本机凭据。异步调用必须回传发起请求时持有的作用域。 */
internal class AccountSession {
    // 进度单独发布，避免每次网络请求都刷新账号资料和导航根视图。
    val sync = MutableStateFlow<Pair<SessionScope, SyncPhase>?>(null)

    private val _state = MutableStateFlow<AccountState?>(null)
    val state = _state.asStateFlow()

    private val mutableNavigation = MutableStateFlow(SessionNavigationState(false, null))
    val navigation = mutableNavigation.asStateFlow()

    // 当前活跃会话的本地资料提交修订号，仅在主线程维护，随会话切换归零。
    private var nicknameRevision = 0L
    private var avatarRevision = 0L

    /** 主线程先确定本地空间，再一次性发布就绪状态及代次，防止游客导航抢先挂载。 */
    fun publishNavigation() {
        mutableNavigation.value = SessionNavigationState(true, state.value?.sessionKey)
    }

    fun start(
        userId: String,
        email: String? = null,
        nickname: String? = null,
        avatarUrl: String? = null,
    ): SessionScope {
        val scope = SessionScope(userId)
        nicknameRevision = 0L
        avatarRevision = 0L
        sync.value = null
        _state.value = AccountState(
            scope = scope,
            nickname = ProfileInputRules.normalizeNickname(nickname),
            email = email?.trim()?.ifEmpty { null },
            avatarUrl = avatarUrl?.trim()?.ifEmpty { null },
        )
        publishNavigation()
        return scope
    }

    /** 对应 checkAccountAccess 的响应。网络故障或未知响应保持待验证，不能离线放行。 */
    fun onAccessChecked(
        scope: SessionScope,
        access: AccountAccess,
        userId: String? = null,
        email: String? = null
    ) {
        val next = if (access == AccountAccess.Active && userId != scope.userId) {
            AccountAccess.ReauthenticationRequired
        } else access
        _state.update { state ->
            // 已拒绝的会话只能通过重新登录建立新代次，迟到的成功不得恢复访问。
            if (state?.scope !== scope || state.access == AccountAccess.ReauthenticationRequired) state
            else if (next == AccountAccess.ReauthenticationRequired) AccountState(
                scope,
                next,
                email = state.email
            )
            else state.copy(access = next, email = email ?: state.email)
        }
    }

    /** 捕获当前活跃会话的本地资料修订快照，供远端拉取完成后按字段比对。 */
    fun captureProfileBaseline(scope: SessionScope): ProfileBaseline? {
        val current = _state.value ?: return null
        if (current.scope !== scope || current.access != AccountAccess.Active) return null
        return ProfileBaseline(scope, nicknameRevision, avatarRevision)
    }

    fun publishNickname(scope: SessionScope, nickname: String?): Boolean {
        val applied = updateProfile(scope) {
            it.copy(nickname = ProfileInputRules.normalizeNickname(nickname))
        }
        if (applied) nicknameRevision++
        return applied
    }

    fun publishAvatar(scope: SessionScope, avatarUrl: String): Boolean {
        val applied = updateProfile(scope) { it.copy(avatarUrl = avatarUrl) }
        if (applied) avatarRevision++
        return applied
    }

    /**
     * 按字段应用云端回读资料：仅更新自 [baseline] 以来本机未修改过的字段。
     * [avatar] 为 [RemoteAvatar.Unavailable] 时保留现有头像，避免网络抖动清空头像展示。
     */
    fun applyRemoteProfile(
        baseline: ProfileBaseline,
        nickname: String?,
        avatar: RemoteAvatar,
    ): RemoteProfileApplyResult {
        val normalizedNickname = ProfileInputRules.normalizeNickname(nickname)
        val currentNicknameRev = nicknameRevision
        val currentAvatarRev = avatarRevision
        var applied = false
        var replacedAvatar: String? = null
        _state.update { state ->
            if (state?.scope !== baseline.scope || state.access != AccountAccess.Active) {
                applied = false
                replacedAvatar = null
                return@update state
            }
            val nextNickname =
                if (currentNicknameRev == baseline.nicknameRevision) normalizedNickname else state.nickname
            val nextAvatar = if (currentAvatarRev == baseline.avatarRevision) {
                when (avatar) {
                    RemoteAvatar.None -> null
                    is RemoteAvatar.Ready -> avatar.url
                    RemoteAvatar.Unavailable -> state.avatarUrl
                }
            } else {
                state.avatarUrl
            }
            if (nextNickname == state.nickname && nextAvatar == state.avatarUrl) {
                applied = false
                replacedAvatar = null
                state
            } else {
                applied = true
                replacedAvatar = state.avatarUrl?.takeIf { it != nextAvatar }
                state.copy(nickname = nextNickname, avatarUrl = nextAvatar)
            }
        }
        return RemoteProfileApplyResult(applied = applied, replacedAvatarPath = replacedAvatar)
    }

    // 按会话代次更新单个字段，保留请求期间收到的其他资料变化；返回是否已写入当前活跃会话。
    private inline fun updateProfile(
        scope: SessionScope,
        change: (AccountState) -> AccountState
    ): Boolean {
        var applied = false
        _state.update { state ->
            if (state?.scope === scope && state.access == AccountAccess.Active) {
                applied = true
                change(state)
            } else {
                applied = false
                state
            }
        }
        return applied
    }

    fun signOut(scope: SessionScope) {
        if (_state.value?.scope === scope) {
            nicknameRevision = 0L
            avatarRevision = 0L
        }
        _state.update { if (it?.scope === scope) null else it }
        sync.update { if (it?.first === scope) null else it }
        publishNavigation()
    }
}

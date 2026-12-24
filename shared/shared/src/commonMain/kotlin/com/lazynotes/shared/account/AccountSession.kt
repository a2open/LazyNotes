package com.lazynotes.shared.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 会话代次令牌：登录成功或冷启动恢复时创建，续期沿用。
 * 故意使用普通类按对象引用（===）比较，而非按 UID 值比较，
 * 防止同一 UID 退出后重新登录时，旧会话发出的迟到响应覆盖新会话状态。
 */
internal class SessionScope(val userId: String) {
    init {
        require(userId.isNotBlank())
    }
}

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
 * @property nickname 最近一次接受的昵称，尚未加载或内容为空时为 null。
 */
@ConsistentCopyVisibility
data class AccountState internal constructor(
    internal val scope: SessionScope,
    val access: AccountAccess = AccountAccess.Pending,
    val nickname: String? = null,
) {
    /** 当前空间的稳定标识，不能用邮箱替代。 */
    val userId: String get() = scope.userId
}

/** null 表示游客。异步调用必须回传发起请求时持有的作用域。 */
internal class AccountSession {
    private val _state = MutableStateFlow<AccountState?>(null)
    val state = _state.asStateFlow()

    fun start(userId: String): SessionScope {
        val scope = SessionScope(userId)
        _state.value = AccountState(scope)
        return scope
    }

    /** 对应 checkAccountAccess 的响应。网络故障或未知响应保持待验证，不能离线放行。 */
    fun onAccessChecked(scope: SessionScope, access: AccountAccess, userId: String? = null) {
        val next = if (access == AccountAccess.Active && userId != scope.userId) {
            AccountAccess.ReauthenticationRequired
        } else access
        _state.update { state ->
            // 已拒绝的会话只能通过重新登录建立新代次，迟到的成功不得恢复访问。
            if (state?.scope !== scope || state.access == AccountAccess.ReauthenticationRequired) state
            else if (next == AccountAccess.ReauthenticationRequired) AccountState(scope, next)
            else state.copy(access = next)
        }
    }

    fun onProfileLoaded(scope: SessionScope, nickname: String?) {
        _state.update { state ->
            // 即使 UID 相同，退出前发出的资料请求也不能覆盖重新登录后的昵称。
            if (state?.scope === scope && state.access == AccountAccess.Active) {
                state.copy(nickname = nickname?.trim()?.ifEmpty { null })
            } else state
        }
    }

    fun signOut(scope: SessionScope) {
        _state.update { if (it?.scope === scope) null else it }
    }
}

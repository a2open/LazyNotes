package com.lazynotes.shared.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 登录成功或冷启动恢复时创建，续期沿用。按实例区分同一 UID 的两次登录，防止旧请求跨会话生效。 */
internal class SessionScope(val userId: String) {
    init {
        require(userId.isNotBlank())
    }
}

/**
 * Pending 保留本地身份，等待服务端核验。Active 允许同步。
 * ReauthenticationRequired 表示当前会话已失效，必须重新登录，刷新无法恢复权限。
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
    private val current = MutableStateFlow<AccountState?>(null)
    val state = current.asStateFlow()

    fun start(userId: String): SessionScope {
        val scope = SessionScope(userId)
        current.value = AccountState(scope)
        return scope
    }

    /** 对应 checkAccountAccess 的响应。网络故障或未知响应保持待验证，不能离线放行。 */
    fun onAccessChecked(scope: SessionScope, access: AccountAccess, uid: String? = null) {
        val next = if (access == AccountAccess.Active && uid != scope.userId) {
            AccountAccess.ReauthenticationRequired
        } else access
        current.update { state ->
            // 已拒绝的会话只能通过重新登录建立新代次，迟到的成功不得恢复访问。
            if (state?.scope !== scope || state.access == AccountAccess.ReauthenticationRequired) state
            else if (next == AccountAccess.ReauthenticationRequired) AccountState(scope, next)
            else state.copy(access = next)
        }
    }

    fun onProfileLoaded(scope: SessionScope, nickname: String?) {
        current.update { state ->
            // 即使 UID 相同，退出前发出的资料请求也不能覆盖重新登录后的昵称。
            if (state?.scope === scope && state.access == AccountAccess.Active) {
                state.copy(nickname = nickname?.trim()?.ifEmpty { null })
            } else state
        }
    }

    fun signOut(scope: SessionScope) {
        current.update { if (it?.scope === scope) null else it }
    }
}

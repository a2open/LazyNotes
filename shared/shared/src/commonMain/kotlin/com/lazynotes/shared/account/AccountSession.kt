package com.lazynotes.shared.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 每次登录或读取本地凭据都会生成新实例，同一账号重新登录也不复用。 */
internal class SessionScope(val userId: String) {
    init {
        require(userId.isNotBlank())
    }
}

/** 本地恢复后须经服务端确认方可同步，网络故障保留本地账号。 */
internal enum class AccountAccess { Pending, Active, ReauthenticationRequired }

/** 只发布业务状态，访问令牌和刷新令牌不进入页面状态。 */
internal data class AccountState(
    val scope: SessionScope,
    val access: AccountAccess = AccountAccess.Pending,
    val nickname: String? = null,
)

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
    fun onAccessChecked(scope: SessionScope, access: String?, uid: String? = null) {
        val next = when (access) {
            "ACTIVE" -> if (uid == scope.userId) AccountAccess.Active else AccountAccess.ReauthenticationRequired
            "REAUTHENTICATE" -> AccountAccess.ReauthenticationRequired
            else -> AccountAccess.Pending
        }
        current.update { state ->
            // 已拒绝的会话只能通过重新登录建立新代次，迟到的成功不得恢复访问。
            if (state?.scope !== scope || state.access == AccountAccess.ReauthenticationRequired) state
            else if (next == AccountAccess.ReauthenticationRequired) AccountState(scope, next)
            else state.copy(access = next)
        }
    }

    fun onProfileLoaded(scope: SessionScope, nickname: String?) {
        current.update { state ->
            if (state?.scope === scope && state.access == AccountAccess.Active) {
                state.copy(nickname = nickname?.trim()?.ifEmpty { null })
            } else state
        }
    }

    fun signOut(scope: SessionScope) {
        current.update { if (it?.scope === scope) null else it }
    }
}

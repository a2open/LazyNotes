package com.lazynotes.shared.account

/**
 * 共享层内部令牌提供与失效回执契约：
 * 由 [AccountStore] 实现，供资料、安全、同步及后续后台协调器只读获取当前活跃会话令牌，
 * 并统一将 401 过期或明确拒绝回传至认证状态机，避免业务模块直接接触凭据细节。
 */
internal interface ActiveTokenProvider {
    /** 仅当 [owner] 仍是当前活跃会话且 UID 匹配时返回内存中的访问令牌。 */
    fun accessTokenFor(owner: SessionScope): String?

    /** 仅当 [uid] 与当前活跃会话一致时返回访问令牌（供按 UID 签名的云函数调用）。 */
    fun accessTokenForUser(uid: String): String?

    /** 访问令牌过期（401）时回传；仅当 [usedToken] 仍对应当前活跃会话时触发续期。 */
    fun onAccessTokenExpired(uid: String, usedToken: String)

    /** 服务端明确拒绝账号或会话时回传；仅当 [usedToken] 仍对应当前活跃会话时吊销会话。 */
    fun onSessionRejected(uid: String, usedToken: String)
}

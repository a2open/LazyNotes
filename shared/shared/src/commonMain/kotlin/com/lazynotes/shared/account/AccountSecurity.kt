package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.profile.AccountExitService
import com.lazynotes.shared.profile.DeleteRemoteOutcome
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** 安全请求只接受当前会话的令牌。注销邮箱由云函数从运行时身份反查。 */
internal class AccountSecurity(
    private val client: CloudBaseClient?,
    private val token: (SessionScope) -> String?,
) : AccountExitService {
    @Serializable
    private data class Reply(val status: String)

    override suspend fun sendDeleteVerificationCode(owner: SessionScope, email: String) {
        val reply = checkNotNull(client).callFunction<Map<String, String>, Reply>(
            "deleteAccountData", mapOf("action" to "sendCode"), checkNotNull(token(owner)),
        )
        check(reply.status == "CODE_SENT")
    }

    override suspend fun deleteAccount(
        owner: SessionScope,
        verificationCode: String,
        resumingCleanup: Boolean,
    ): DeleteRemoteOutcome {
        val access = if (resumingCleanup) owner.cleanupToken else token(owner)
        val reply = checkNotNull(client).callFunction<Map<String, String>, Reply>(
            "deleteAccountData",
            mapOf(
                "action" to "delete",
                "verificationCode" to if (resumingCleanup) "" else verificationCode
            ),
            checkNotNull(access),
        )
        // 冻结会撤销普通业务令牌，仅保留同一会话内续跑所需的短期凭据。
        return when (reply.status) {
            "COMPLETED" -> {
                owner.cleanupToken = null
                DeleteRemoteOutcome.Completed
            }

            "CLEANUP_INTERRUPTED" -> {
                owner.cleanupToken = access
                DeleteRemoteOutcome.CleanupInterrupted
            }

            "INVALID_CODE" -> DeleteRemoteOutcome.InvalidCode
            "EXPIRED_CODE" -> DeleteRemoteOutcome.ExpiredCode
            else -> DeleteRemoteOutcome.Unavailable
        }
    }

    suspend fun sendPasswordCode(owner: SessionScope) {
        val reply = checkNotNull(client).postJson<Map<String, String>, JsonObject>(
            "/auth/v1/user/reauthenticate",
            mapOf("verify_opt" to "email_code"),
            checkNotNull(token(owner)),
        )
        check("error" !in reply)
    }

    suspend fun changePassword(owner: SessionScope, old: String, password: String, code: String) {
        val api = checkNotNull(client)
        val body = mapOf(
            "old_password" to old, "new_password" to password,
            "confirm_password" to password, "verify_code" to code.trim(),
        )
        val response = api.postRawJson(
            "/auth/v1/user/password",
            api.json.encodeToString(body),
            checkNotNull(token(owner)),
            HttpMethod.Patch,
        )
        if (response.isNotBlank()) check("error" !in api.json.decodeFromString<JsonObject>(response))
    }
}

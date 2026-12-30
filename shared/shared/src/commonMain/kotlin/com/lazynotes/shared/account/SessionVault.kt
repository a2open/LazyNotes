package com.lazynotes.shared.account

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 各平台按环境独立存储，调用方负责在后台串行读写。null 表示没有凭据，临时锁定等读取故障会抛出异常。 */
internal interface SessionVault {
    fun read(): String?
    fun write(value: String)

    /** 删除当前环境的本地凭据，允许重复调用。 */
    fun clear()
}

/** 只持久化账号标识和刷新凭据，不落盘短期访问令牌与密码；冷启动恢复后再重新换取访问令牌并核验身份。 */
@Serializable
internal class StoredSession(
    @SerialName("uid") val userId: String,
    @SerialName("refresh") val refreshToken: String,
)

private val sessionJson = Json { ignoreUnknownKeys = true }

internal fun SessionVault.readSession(): StoredSession? {
    val raw = read() ?: return null
    val parsed = runCatching {
        sessionJson.decodeFromString<StoredSession>(raw).also {
            check(it.userId.isNotBlank() && it.refreshToken.isNotBlank())
        }
    }.getOrNull()
    if (parsed == null) {
        // 本地凭据格式损坏无法恢复，直接清理并回退为无凭据，避免冷启动死循环。
        clearQuietly()
    }
    return parsed
}

internal fun SessionVault.clearQuietly() {
    try {
        clear()
    } catch (_: Exception) {
    }
}

internal fun SessionVault.saveSession(tokens: AuthTokens) =
    write(sessionJson.encodeToString(StoredSession(tokens.userId, tokens.refreshToken)))

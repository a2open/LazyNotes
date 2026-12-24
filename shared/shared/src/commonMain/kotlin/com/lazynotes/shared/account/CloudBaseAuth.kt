package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.cloudbase.CloudBaseHttpException
import com.lazynotes.shared.cloudbase.CloudBaseProtocolException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 登录和刷新共用的返回值。使用普通类，避免自动生成包含凭据的 toString。
 * @property userId 认证服务返回的账号标识，须与云函数识别的身份一致。
 * @property accessToken 调用云函数时使用的访问令牌，仅保留在内存中。
 * @property refreshToken 换取下一批令牌的刷新凭据，轮换后需替换本地旧值。
 * @property expiresInSeconds 访问令牌的有效时长，单位为秒。
 */
internal class AuthTokens(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
)

/** 认证或账号状态被服务端明确拒绝（密码错误、刷新凭据失效、账号冻结/删除），须清除本地凭据并要求重新登录。 */
internal class AuthRejectedException(message: String? = null) : Exception(message)

/** 网络抖动、网关异常或限流等临时故障；离线优先策略下不得踢用户下线，仅暂停同步保留重试机会。 */
internal class AuthUnavailableException(message: String? = null, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * 登录和刷新负责换取令牌，[verifyAccess] 单独调用云函数实时核验账号状态。
 * CloudBase 账号被冻结或删除后旧访问令牌过期前仍可能有效，因此拿到令牌后不能直接放行同步。
 */
internal interface AuthApi {
    suspend fun login(email: String, password: String): AuthTokens
    suspend fun refresh(refreshToken: String): AuthTokens
    /** 核验成功时返回展示邮箱，旧版云函数未提供时返回空值。 */
    suspend fun verifyAccess(tokens: AuthTokens): String?
}

/** 仅负责账号认证与访问核验的业务协议映射，底层传输与连接池委托给 [CloudBaseClient]。 */
internal class CloudBaseAuth(private val client: CloudBaseClient) : AuthApi {
    override suspend fun login(email: String, password: String): AuthTokens = executeAuth {
        client.postAuth<SignInRequest, TokenResponse>(
            endpoint = "signin",
            body = SignInRequest(username = email.trim(), password = password),
        ).toAuthTokens()
    }

    override suspend fun refresh(refreshToken: String): AuthTokens = executeAuth {
        client.postAuth<RefreshTokenRequest, TokenResponse>(
            endpoint = "token",
            body = RefreshTokenRequest(refreshToken = refreshToken),
        ).toAuthTokens()
    }

    override suspend fun verifyAccess(tokens: AuthTokens) = executeAuth {
        // 请求体不传 UID。云函数从访问令牌识别调用者，客户端再与认证服务返回的 UID 核对。
        val response = client.callFunction<EmptyRequest, AccessCheckResponse>(
            name = "checkAccountAccess",
            body = EmptyRequest(),
            accessToken = tokens.accessToken,
        )
        when (val access = response.access.requireNonBlank("access")) {
            "ACTIVE" -> if (response.uid.requireNonBlank("uid") != tokens.userId) {
                throw AuthRejectedException("Verified uid mismatch")
            }
            "REAUTHENTICATE" -> throw AuthRejectedException("Reauthentication required")
            else -> throw AuthUnavailableException("Unexpected access state: $access")
        }
        response.email?.trim()?.ifEmpty { null }
    }

    private suspend inline fun <T> executeAuth(block: () -> T): T = try {
        block()
    } catch (error: CloudBaseHttpException) {
        // 只认明确的密码错误或刷新凭据失效，网关错误、限流等保留重试机会。
        if (error.statusCode == 400 && error.errorCode in REJECTED_ERROR_CODES) {
            throw AuthRejectedException("Auth error ${error.errorCode}")
        }
        throw AuthUnavailableException(error.message, error)
    } catch (error: CloudBaseProtocolException) {
        throw AuthUnavailableException(error.message, error)
    }

    private fun TokenResponse.toAuthTokens(): AuthTokens {
        val lifetime = expiresIn?.takeIf { it > 0 }
            ?: throw AuthUnavailableException("Missing or invalid expires_in")
        return AuthTokens(
            userId = sub.requireNonBlank("sub"),
            accessToken = accessToken.requireNonBlank("access_token"),
            refreshToken = refreshToken.requireNonBlank("refresh_token"),
            expiresInSeconds = lifetime,
        )
    }

    private fun String?.requireNonBlank(field: String): String =
        this?.takeIf { it.isNotBlank() } ?: throw AuthUnavailableException("Missing field $field")

    @Serializable
    private data class SignInRequest(
        val username: String,
        val password: String,
    )

    @Serializable
    private data class RefreshTokenRequest(
        @SerialName("grant_type") val grantType: String = "refresh_token",
        @SerialName("refresh_token") val refreshToken: String,
    )

    @Serializable
    private data class TokenResponse(
        val sub: String? = null,
        @SerialName("access_token") val accessToken: String? = null,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long? = null,
    )

    @Serializable
    private class EmptyRequest

    @Serializable
    private data class AccessCheckResponse(
        val access: String? = null,
        val uid: String? = null,
        val email: String? = null,
    )

    private companion object {
        val REJECTED_ERROR_CODES = setOf("4026", "4043")
    }
}

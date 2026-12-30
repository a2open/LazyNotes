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

/** 认证表单或注册流程的可分类业务失败，携带 [reason] 供页面直接提示用户。 */
internal class AuthActionException(
    val reason: AuthFailureReason,
    message: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

/** 邮箱验证码发送成功返回的校验会话。 */
internal data class VerificationChallenge(
    val verificationId: String,
    val expiresInSeconds: Long,
)

/**
 * 登录和刷新负责换取令牌，[verifyAccess] 单独调用云函数实时核验账号状态。
 * CloudBase 账号被冻结或删除后旧访问令牌过期前仍可能有效，因此拿到令牌后不能直接放行同步。
 */
internal interface AuthApi {
    suspend fun login(email: String, password: String): AuthTokens
    suspend fun refresh(refreshToken: String): AuthTokens

    /** 核验成功时返回展示邮箱，旧版云函数未提供时返回空值。 */
    suspend fun verifyAccess(tokens: AuthTokens): String?

    /** 发送注册邮箱验证码。仅当邮箱未注册时允许发码。 */
    suspend fun sendSignupCode(email: String): VerificationChallenge =
        throw AuthUnavailableException("Signup verification not supported")

    /** 校验邮箱验证码并换取注册使用的 `verification_token`。 */
    suspend fun verifyCode(verificationId: String, code: String): String =
        throw AuthUnavailableException("Code verification not supported")

    /** 使用已校验的邮箱凭据与密码创建新账号并返回令牌。 */
    suspend fun signUp(email: String, password: String, verificationToken: String): AuthTokens =
        throw AuthUnavailableException("Signup not supported")
}

/** 仅负责账号认证与访问核验的业务协议映射，底层传输与连接池委托给 [CloudBaseClient]。 */
internal class CloudBaseAuth(private val client: CloudBaseClient) : AuthApi {
    override suspend fun login(email: String, password: String): AuthTokens =
        executeAuth("signin") {
            client.postAuth<SignInRequest, TokenResponse>(
                endpoint = "signin",
                body = SignInRequest(username = email.trim(), password = password),
            ).toAuthTokens()
        }

    override suspend fun refresh(refreshToken: String): AuthTokens = executeAuth("token") {
        client.postAuth<RefreshTokenRequest, TokenResponse>(
            endpoint = "token",
            body = RefreshTokenRequest(refreshToken = refreshToken),
        ).toAuthTokens()
    }

    override suspend fun verifyAccess(tokens: AuthTokens) = executeAuth("checkAccountAccess") {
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

    override suspend fun sendSignupCode(email: String): VerificationChallenge =
        executeSignup("verification") {
            val response = client.postAuth<SendVerificationRequest, SendVerificationResponse>(
                endpoint = "verification",
                // CloudBase gRPC/Protobuf 的 SendVerificationCodeRequest.Target 枚举值为 NOT_USER / USER / ANY。
                body = SendVerificationRequest(email = email.trim(), target = "NOT_USER"),
            )
            if (response.isUser == true) {
                throw AuthActionException(
                    AuthFailureReason.EmailAlreadyRegistered,
                    "Email already registered"
                )
            }
            val id = response.verificationId.requireNonBlank("verification_id")
            val expires = (response.expiresIn ?: 600L).coerceAtLeast(60L)
            VerificationChallenge(verificationId = id, expiresInSeconds = expires)
        }

    override suspend fun verifyCode(verificationId: String, code: String): String =
        executeSignup("verification/verify") {
            val response = client.postAuth<VerifyCodeRequest, VerifyCodeResponse>(
                endpoint = "verification/verify",
                body = VerifyCodeRequest(
                    verificationId = verificationId,
                    verificationCode = code.trim(),
                ),
            )
            response.verificationToken.requireNonBlank("verification_token")
        }

    override suspend fun signUp(
        email: String,
        password: String,
        verificationToken: String
    ): AuthTokens =
        executeSignup("signup") {
            // 遵循产品决策 Q27：注册不要求填写用户名，避免传 username 触发额外校验。
            client.postAuth<SignUpRequest, TokenResponse>(
                endpoint = "signup",
                body = SignUpRequest(
                    email = email.trim(),
                    verificationToken = verificationToken,
                    password = password,
                ),
            ).toAuthTokens()
        }

    private suspend inline fun <T> executeAuth(endpoint: String, block: () -> T): T = try {
        block()
    } catch (error: AuthActionException) {
        throw error
    } catch (error: CloudBaseHttpException) {
        val err = error.error?.lowercase()
        val rateLimited = endpoint == "signin" && (
            error.statusCode == 429 || error.errorCode in RATE_LIMIT_ERROR_CODES ||
                err == "captcha_required" || err?.contains("limit") == true
            )
        if (rateLimited) {
            throw AuthActionException(AuthFailureReason.RateLimited, error.message, error)
        }
        val rejectedSignin = endpoint == "signin" && error.statusCode == 400 &&
            (error.errorCode in REJECTED_ERROR_CODES || err in REJECTED_SIGNIN_ERRORS)
        val rejectedRefresh = endpoint != "signin" && error.statusCode == 400 &&
            error.errorCode in REJECTED_ERROR_CODES
        if (rejectedSignin || rejectedRefresh) {
            throw AuthRejectedException("Auth error ${error.errorCode ?: error.error}")
        }
        throw AuthUnavailableException(error.message, error)
    } catch (error: CloudBaseProtocolException) {
        throw AuthUnavailableException(error.message, error)
    }

    private suspend inline fun <T> executeSignup(endpoint: String, block: () -> T): T = try {
        block()
    } catch (error: AuthActionException) {
        throw error
    } catch (error: CloudBaseHttpException) {
        mapSignupError(endpoint, error)
    } catch (error: CloudBaseProtocolException) {
        throw AuthUnavailableException(error.message, error)
    }

    private fun mapSignupError(endpoint: String, error: CloudBaseHttpException): Nothing {
        val grpcCode = error.code?.uppercase()
        val err = error.error?.lowercase()
        val code = error.errorCode
        val desc = error.errorDescription?.lowercase()
        val reason = when {
            // 4028 为图形验证码风控挑战，直接映射为频率/安全受限并终止，绝不尝试绕过。
            error.statusCode == 429 || grpcCode == "RESOURCE_EXHAUSTED" || code in RATE_LIMIT_ERROR_CODES ||
                err == "captcha_required" || err?.contains("limit") == true ||
                desc?.contains("limit") == true || desc?.contains("frequent") == true ||
                desc?.contains("频繁") == true -> AuthFailureReason.RateLimited

            grpcCode == "ALREADY_EXISTS" || code == "6" || err?.contains("already_exists") == true ||
                desc?.contains("already exists") == true || desc?.contains("已存在") == true ||
                desc?.contains("已注册") == true -> AuthFailureReason.EmailAlreadyRegistered

            err == "weak_password" || code == "4005" || desc?.contains("signuprequest.password") == true ||
                desc?.contains("weak password") == true || desc?.contains("密码") == true ->
                AuthFailureReason.WeakPassword

            err == "invalid_email" || desc?.contains(".email") == true ||
                (endpoint == "verification" && error.statusCode == 400 &&
                    code in INVALID_CODE_ERROR_CODES && desc?.contains("enum") != true) ->
                AuthFailureReason.InvalidEmail

            err?.contains("expired") == true || desc?.contains("expired") == true ||
                desc?.contains("过期") == true -> AuthFailureReason.VerificationExpired

            endpoint == "signup" && error.statusCode == 400 &&
                (err?.contains("verification") == true || err?.contains("token") == true ||
                    desc?.contains("jwt") == true || desc?.contains("token") == true ||
                    desc?.contains("验证码") == true) ->
                AuthFailureReason.VerificationExpired

            endpoint == "verification/verify" && error.statusCode == 400 &&
                (err == "invalid_verification_code" || code in INVALID_CODE_ERROR_CODES ||
                    desc?.contains("验证码") == true || desc?.contains("verification code") == true) ->
                AuthFailureReason.InvalidVerificationCode

            else -> throw AuthUnavailableException(error.message, error)
        }
        throw AuthActionException(reason, error.message, error)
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
    private data class SendVerificationRequest(
        val email: String,
        val target: String,
    )

    @Serializable
    private data class SendVerificationResponse(
        @SerialName("verification_id") val verificationId: String? = null,
        @SerialName("is_user") val isUser: Boolean? = null,
        @SerialName("expires_in") val expiresIn: Long? = null,
    )

    @Serializable
    private data class VerifyCodeRequest(
        @SerialName("verification_id") val verificationId: String,
        @SerialName("verification_code") val verificationCode: String,
    )

    @Serializable
    private data class VerifyCodeResponse(
        @SerialName("verification_token") val verificationToken: String? = null,
    )

    @Serializable
    private data class SignUpRequest(
        val email: String,
        @SerialName("verification_token") val verificationToken: String,
        val password: String,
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
        val REJECTED_SIGNIN_ERRORS =
            setOf("invalid_username_or_password", "user_not_found", "invalid_grant")
        val RATE_LIMIT_ERROR_CODES = setOf("8", "4028", "4029")
        val INVALID_CODE_ERROR_CODES = setOf("3", "4001")
    }
}

package com.lazynotes.shared.account

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

/**
 * 登录和刷新共用的返回值。使用普通类，避免自动生成包含凭据的 toString。
 * @property uid 认证服务返回的账号标识，须与云函数识别的身份一致。
 * @property access 调用云函数时使用的访问令牌，仅保留在内存中。
 * @property refresh 换取下一批令牌的刷新凭据，轮换后需替换本地旧值。
 * @property expiresIn 访问令牌的有效时长，单位为秒。
 */
internal class Tokens(val uid: String, val access: String, val refresh: String, val expiresIn: Long)

internal class AuthRejected : Exception()
internal class AuthUnavailable : Exception()

/** 登录和刷新负责取得令牌，[verify] 单独核验服务端当前是否允许该账号访问。 */
internal interface AuthApi {
    suspend fun login(email: String, password: String): Tokens
    suspend fun refresh(refreshToken: String): Tokens
    suspend fun verify(tokens: Tokens)
}

internal fun authClient() = HttpClient {
    // 认证请求携带密码或令牌，禁止跟随重定向将请求转发到其他地址。
    followRedirects = false
    install(HttpTimeout) { requestTimeoutMillis = 15_000 }
}

/** 只接受单个环境标识，禁止把用户凭据发送到自定义主机。 */
internal class CloudBaseAuth(environment: String, clientFactory: () -> HttpClient = ::authClient) :
    AuthApi {
    private val base = "https://$environment.api.tcloudbasegateway.com"

    // 游客启动只读取本地凭据，不初始化网络引擎。
    private val client = lazy(clientFactory)

    fun close() {
        if (client.isInitialized()) client.value.close()
    }

    init {
        require(validEnvironment(environment))
    }

    override suspend fun login(email: String, password: String) = tokens("signin", buildJsonObject {
        put("username", email.trim())
        put("password", password)
    })

    override suspend fun refresh(refreshToken: String) = tokens("token", buildJsonObject {
        put("grant_type", "refresh_token")
        put("refresh_token", refreshToken)
    })

    private suspend fun tokens(path: String, body: JsonObject): Tokens {
        val json = post("/auth/v1/$path", body)
        val lifetime = json["expires_in"]?.jsonPrimitive?.longOrNull ?: throw AuthUnavailable()
        if (lifetime !in 1..31_536_000) throw AuthUnavailable()
        return Tokens(
            json.field("sub"),
            json.field("access_token"),
            json.field("refresh_token"),
            lifetime
        )
    }

    override suspend fun verify(tokens: Tokens) {
        // 请求体不传 UID。云函数从访问令牌识别调用者，客户端再与认证服务返回的 UID 核对。
        val json = post("/v1/functions/checkAccountAccess", buildJsonObject {}, tokens.access)
        when (json.field("access")) {
            "ACTIVE" -> if (json.field("uid") != tokens.uid) throw AuthRejected()
            "REAUTHENTICATE" -> throw AuthRejected()
            else -> throw AuthUnavailable()
        }
    }

    private suspend fun post(path: String, body: JsonObject, token: String? = null): JsonObject {
        val response = client.value.post(base + path) {
            contentType(ContentType.Application.Json)
            if (token != null) bearerAuth(token)
            setBody(body.toString())
        }
        val json = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        if (!response.status.isSuccess()) {
            // 只认明确的密码错误或刷新凭据失效，网关错误、限流等保留重试机会。
            val code = json["error_code"]?.jsonPrimitive?.content
            if (response.status.value == 400 && code in setOf("4026", "4043")) throw AuthRejected()
            throw AuthUnavailable()
        }
        return json
    }

    private fun JsonObject.field(key: String): String =
        this[key]?.jsonPrimitive?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            ?: throw AuthUnavailable()
}

internal fun validEnvironment(value: String) = Regex("[a-z0-9][a-z0-9-]{0,62}").matches(value)

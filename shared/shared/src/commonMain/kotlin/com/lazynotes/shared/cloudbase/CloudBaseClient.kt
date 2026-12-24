package com.lazynotes.shared.cloudbase

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 网关返回非 2xx 状态码；[errorCode] 为响应体中可选的业务错误码，非 JSON 错误页时为 null。 */
internal class CloudBaseHttpException(
    val statusCode: Int,
    val errorCode: String?,
) : Exception("CloudBase HTTP $statusCode${errorCode?.let { " (error_code=$it)" }.orEmpty()}")

/** 响应体无法按预期协议解码。 */
internal class CloudBaseProtocolException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

internal fun createCloudBaseHttpClient() = HttpClient {
    // 网关请求可能携带密码或访问令牌，禁止跟随重定向将请求转发到其他地址。
    followRedirects = false
    install(HttpTimeout) { requestTimeoutMillis = 15_000 }
}

/**
 * CloudBase 国内站共享传输底座，供认证、资料与同步等业务服务组合复用同一 [HttpClient] 连接池。
 * 遵循本地优先原则：延迟初始化网络引擎，游客启动不触发任何网络资源创建。
 */
internal class CloudBaseClient(
    environment: String,
    clientFactory: () -> HttpClient = ::createCloudBaseHttpClient,
) {
    private val baseUrl = "https://$environment.api.tcloudbasegateway.com"
    private val httpClient = lazy(clientFactory)

    @PublishedApi
    internal val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    init {
        require(environment.isNotBlank())
    }

    /** 调用 CloudBase 认证接口（`/auth/v1/<endpoint>`）。 */
    suspend inline fun <reified Req, reified Res> postAuth(
        endpoint: String,
        body: Req,
    ): Res = postJson("/auth/v1/$endpoint", body)

    /** 调用带用户访问令牌的 CloudBase 云函数（`/v1/functions/<name>`）。 */
    suspend inline fun <reified Req, reified Res> callFunction(
        name: String,
        body: Req,
        accessToken: String,
    ): Res = postJson("/v1/functions/$name", body, bearerToken = accessToken)

    @PublishedApi
    internal suspend inline fun <reified Req, reified Res> postJson(
        path: String,
        body: Req,
        bearerToken: String? = null,
    ): Res {
        val responseText = postRawJson(path, json.encodeToString(body), bearerToken)
        return try {
            json.decodeFromString<Res>(responseText)
        } catch (error: Exception) {
            throw CloudBaseProtocolException("Invalid JSON response for $path", error)
        }
    }

    @PublishedApi
    internal suspend fun postRawJson(
        path: String,
        bodyJson: String,
        bearerToken: String? = null,
    ): String {
        val response = httpClient.value.post(baseUrl + path) {
            contentType(ContentType.Application.Json)
            if (bearerToken != null) bearerAuth(bearerToken)
            setBody(bodyJson)
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val errorCode = runCatching {
                json.decodeFromString<GatewayErrorBody>(text).errorCode?.contentOrNull
            }.getOrNull()
            throw CloudBaseHttpException(response.status.value, errorCode)
        }
        return text
    }

    fun close() {
        if (httpClient.isInitialized()) httpClient.value.close()
    }

    @Serializable
    private data class GatewayErrorBody(
        @SerialName("error_code") val errorCode: JsonPrimitive? = null,
    )
}

private val ENVIRONMENT_ID_PATTERN = Regex("[a-z0-9][a-z0-9-]{0,62}")

internal fun isValidEnvironmentId(value: String) = ENVIRONMENT_ID_PATTERN.matches(value)

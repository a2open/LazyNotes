package com.lazynotes.shared.cloudbase

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 网关返回非 2xx 状态码。
 * @property statusCode HTTP 状态码。
 * @property errorCode 响应体中可选的业务或 gRPC 错误码，非 JSON 错误页时为 null。
 * @property error 响应体中可选的业务错误标识（如 `weak_password`、`already_exists`）。
 * @property code 响应体中可选的 gRPC 状态码名称（如 `INVALID_ARGUMENT`、`ALREADY_EXISTS`）。
 * @property errorDescription 响应体中可选的详细错误说明，仅在内部映射失败原因时使用，不直接展示原文。
 */
internal class CloudBaseHttpException(
    val statusCode: Int,
    val errorCode: String?,
    val error: String? = null,
    val code: String? = null,
    val errorDescription: String? = null,
) : Exception("CloudBase HTTP $statusCode${errorCode?.let { " (error_code=$it)" }.orEmpty()}${error?.let { " ($it)" }.orEmpty()}")

/** 响应体无法按预期协议解码。 */
internal class CloudBaseProtocolException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

internal fun createCloudBaseHttpClient() = HttpClient {
    // 网关请求可能携带密码或访问令牌，禁止跟随重定向将请求转发到其他地址。
    followRedirects = false
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        requestTimeoutMillis = 30_000
        socketTimeoutMillis = 30_000
    }
}

/**
 * CloudBase 国内站共享传输底座，供认证、资料与同步等业务服务组合复用同一 [HttpClient] 连接池。
 * 遵循本地优先原则：延迟初始化网络引擎，游客启动不触发任何网络资源创建。
 */
internal class CloudBaseClient(
    environment: String,
    private val deviceIdProvider: (suspend () -> String)? = null,
    clientFactory: () -> HttpClient = ::createCloudBaseHttpClient,
) {
    private val baseUrl = "https://$environment.api.tcloudbasegateway.com"
    private val httpClient = lazy(clientFactory)
    private val deviceIdLock = Mutex()
    private var cachedDeviceId: String? = null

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
        httpMethod: HttpMethod = HttpMethod.Post,
    ): String {
        val deviceId = if (path.startsWith("/auth/v1/")) resolveDeviceId() else null
        val response = httpClient.value.request(baseUrl + path) {
            method = httpMethod
            contentType(ContentType.Application.Json)
            if (deviceId != null) header("x-device-id", deviceId)
            if (bearerToken != null) bearerAuth(bearerToken)
            setBody(bodyJson)
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val errorBody = runCatching {
                json.decodeFromString<GatewayErrorBody>(text)
            }.getOrNull()
            throw CloudBaseHttpException(
                statusCode = response.status.value,
                errorCode = errorBody?.errorCode?.contentOrNull,
                error = errorBody?.error?.takeIf { it.isNotBlank() },
                code = errorBody?.code?.takeIf { it.isNotBlank() },
                errorDescription = errorBody?.errorDescription?.takeIf { it.isNotBlank() },
            )
        }
        return text
    }

    /** 下载签名临时文件（如私有头像），不附带用户认证令牌，并按流限制字节上限防止超大响应耗尽内存。 */
    suspend fun downloadBytes(url: String, maxBytes: Int = 2 * 1024 * 1024): ByteArray {
        require(url.startsWith("https://")) { "仅允许通过 HTTPS 下载文件" }
        require(maxBytes > 0) { "下载上限必须为正数" }
        return httpClient.value.prepareGet(url).execute { response ->
            if (!response.status.isSuccess()) {
                throw CloudBaseHttpException(statusCode = response.status.value, errorCode = null)
            }
            val declaredLength = response.contentLength()
            if (declaredLength != null && (declaredLength <= 0L || declaredLength > maxBytes.toLong())) {
                throw CloudBaseProtocolException("Invalid downloaded file size: $declaredLength")
            }
            val channel = response.bodyAsChannel()
            val chunks = mutableListOf<ByteArray>()
            val scratch = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = channel.readAvailable(scratch, 0, scratch.size)
                if (read == -1) break
                if (read == 0) continue
                total += read
                if (total > maxBytes) {
                    throw CloudBaseProtocolException("Downloaded file exceeded limit: $maxBytes")
                }
                chunks += scratch.copyOf(read)
            }
            if (total == 0) {
                throw CloudBaseProtocolException("Invalid downloaded file size: 0")
            }
            val result = ByteArray(total)
            var offset = 0
            for (chunk in chunks) {
                chunk.copyInto(result, destinationOffset = offset)
                offset += chunk.size
            }
            result
        }
    }

    private suspend fun resolveDeviceId(): String? {
        val provider = deviceIdProvider ?: return null
        cachedDeviceId?.let { return it }
        return deviceIdLock.withLock {
            cachedDeviceId?.let { return@withLock it }
            provider().trim().takeIf { it.isNotEmpty() }?.also { cachedDeviceId = it }
        }
    }

    fun close() {
        if (httpClient.isInitialized()) httpClient.value.close()
    }

    @Serializable
    private data class GatewayErrorBody(
        @SerialName("error_code") val errorCode: JsonPrimitive? = null,
        val error: String? = null,
        val code: String? = null,
        @SerialName("error_description") val errorDescription: String? = null,
    )
}

private val ENVIRONMENT_ID_PATTERN = Regex("[a-z0-9][a-z0-9-]{0,62}")

internal fun isValidEnvironmentId(value: String) = ENVIRONMENT_ID_PATTERN.matches(value)

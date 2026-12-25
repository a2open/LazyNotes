package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.AuthApi
import com.lazynotes.shared.account.AuthRejectedException
import com.lazynotes.shared.account.AuthTokens
import com.lazynotes.shared.account.SessionVault
import com.lazynotes.shared.cloudbase.CloudBaseClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CloudBaseProfileServiceTest {
    private val jpegBytes = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe0.toByte(), 1, 2)

    private class MemoryAvatarFileStore : AvatarFileStore {
        val files = mutableMapOf<String, ByteArray>()
        val discarded = mutableListOf<String>()

        override fun readBytes(path: String, maxBytes: Int): ByteArray {
            val data = files[path] ?: error("missing $path")
            require(data.size in 1..maxBytes)
            return data
        }

        override fun discard(path: String) {
            discarded += path
            files.remove(path)
        }
    }

    // 拉取云端资料直接透出签名 HTTPS 地址，共享层不自行下载图片。
    @Test
    fun fetchProfileReturnsSignedUrlWithoutDownloading() = runTest {
        val requests = mutableListOf<String>()
        val responses = listOf(
            """{"access":"ACTIVE","uid":"u-1","nickname":"小满","avatarFileID":"cloud://env.b/avatars/u-1/a.jpg","avatarUrl":"https://cos.example/signed-avatar?sign=1"}""",
            """{"access":"ACTIVE","uid":"u-1","nickname":"小满","avatarFileID":"cloud://env.b/avatars/u-1/a.jpg","avatarUrl":"http://insecure.example/a.jpg"}""",
            """{"access":"ACTIVE","uid":"u-1","nickname":"小满","avatarFileID":null,"avatarUrl":null}""",
        ).iterator()
        val httpClient = HttpClient(MockEngine { request ->
            requests += request.url.encodedPath
            respond(responses.next(), HttpStatusCode.OK)
        })
        val client = CloudBaseClient("test-env") { httpClient }
        val service = CloudBaseProfileService(
            client = client,
            tokenFor = { if (it == "u-1") "tok-1" else null },
            files = MemoryAvatarFileStore(),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        try {
            val ready = service.fetchProfile("u-1")
            assertEquals("小满", ready.nickname)
            assertEquals(RemoteAvatar.Ready("https://cos.example/signed-avatar?sign=1"), ready.avatar)

            // 非 HTTPS 签名链接视为不可用，避免污染图片加载来源。
            val unavailable = service.fetchProfile("u-1")
            assertEquals(RemoteAvatar.Unavailable, unavailable.avatar)

            // 云端明确无头像时返回 None。
            val none = service.fetchProfile("u-1")
            assertEquals(RemoteAvatar.None, none.avatar)

            assertEquals(listOf("/v1/functions/userProfile", "/v1/functions/userProfile", "/v1/functions/userProfile"), requests)
        } finally {
            client.close()
        }
    }

    // 换头像上传后优先解析签名 URL 并清理临时缩略图；临时签发失败时保留本地文件作为即时回退。
    @Test
    fun saveNicknameAndReplaceAvatarResolveSignedUrlOrFallbackToLocalTempFile() = runTest {
        val bodies = mutableListOf<String>()
        val responses = listOf(
            """{"access":"ACTIVE","uid":"u-1","nickname":"小满"}""",
            """{"access":"ACTIVE","uid":"u-1","nickname":null}""",
            """{"access":"ACTIVE","uid":"u-1","avatarFileID":"cloud://env.b/avatars/u-1/new.png"}""",
            """{"access":"ACTIVE","uid":"u-1","nickname":null,"avatarFileID":"cloud://env.b/avatars/u-1/new.png","avatarUrl":"https://cos.example/new.png?sign=abc"}""",
            """{"access":"ACTIVE","uid":"u-1","avatarFileID":"cloud://env.b/avatars/u-1/fallback.png"}""",
            """{"access":"UNAVAILABLE"}""",
        ).iterator()
        val httpClient = HttpClient(MockEngine { request ->
            bodies += request.body.toByteArray().decodeToString()
            respond(responses.next(), HttpStatusCode.OK)
        })
        val files = MemoryAvatarFileStore().apply {
            files["/cache/avatars/picker_temp.jpg"] = jpegBytes
            files["/cache/avatars/picker_fallback.jpg"] = jpegBytes
            files["/cache/avatars/bad.txt"] = "not-image".encodeToByteArray()
        }
        val client = CloudBaseClient("test-env") { httpClient }
        val service = CloudBaseProfileService(
            client = client,
            tokenFor = { "tok-1" },
            files = files,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        try {
            assertEquals("小满", service.saveNickname("u-1", "  小满  "))
            assertNull(service.saveNickname("u-1", "   "))
            assertTrue(bodies[0].contains(""""action":"updateNickname""""))

            // 非图片字节在本地即拦截，不发往云端。
            assertFailsWith<IllegalArgumentException> {
                service.replaceAvatar("u-1", "/cache/avatars/bad.txt", null)
            }

            // 上传响应未带签名 URL 时自动回读一次签名 URL，成功后清理临时选图文件。
            val resolved = service.replaceAvatar("u-1", "/cache/avatars/picker_temp.jpg", null)
            assertEquals("https://cos.example/new.png?sign=abc", resolved)
            assertEquals(listOf("/cache/avatars/picker_temp.jpg"), files.discarded)
            assertTrue(bodies[2].contains(""""action":"replaceAvatar""""))

            // 回读签名 URL 失败时保留本地缩略图文件，不阻断头像即时展示。
            val fallback = service.replaceAvatar("u-1", "/cache/avatars/picker_fallback.jpg", null)
            assertEquals("/cache/avatars/picker_fallback.jpg", fallback)
            assertTrue(files.files.containsKey("/cache/avatars/picker_fallback.jpg"))
        } finally {
            client.close()
        }
    }

    @Test
    fun reauthenticateAndUnauthorizedTriggerCallbacks() = runTest {
        val responses = listOf(
            HttpStatusCode.OK to """{"access":"REAUTHENTICATE"}""",
            HttpStatusCode.Unauthorized to """{"error":"unauthorized"}""",
        ).iterator()
        val httpClient = HttpClient(MockEngine {
            val (status, body) = responses.next()
            respond(body, status)
        })
        var rejected: Pair<String, String>? = null
        var expired: Pair<String, String>? = null
        val client = CloudBaseClient("test-env") { httpClient }
        val service = CloudBaseProfileService(
            client = client,
            tokenFor = { "tok-1" },
            files = MemoryAvatarFileStore(),
            ioDispatcher = StandardTestDispatcher(testScheduler),
            onRejected = { uid, token -> rejected = uid to token },
            onAccessTokenExpired = { uid, token -> expired = uid to token },
        )
        try {
            assertFailsWith<AuthRejectedException> { service.fetchProfile("u-1") }
            assertEquals("u-1" to "tok-1", rejected)
            assertFailsWith<Exception> { service.saveNickname("u-1", "小满") }
            assertEquals("u-1" to "tok-1", expired)
        } finally {
            client.close()
        }
    }

    @Test
    fun accountStoreHydratesProfileByFieldAndPreservesAvatarWhenUnavailable() = runTest {
        val firstFetchGate = CompletableDeferred<RemoteProfile>()
        val secondFetchGate = CompletableDeferred<RemoteProfile>()
        var fetchCalls = 0
        val profileService = object : ProfileService {
            override suspend fun fetchProfile(userId: String): RemoteProfile = when (++fetchCalls) {
                1 -> firstFetchGate.await()
                else -> secondFetchGate.await()
            }
            override suspend fun saveNickname(userId: String, nickname: String?): String? = nickname
            override suspend fun replaceAvatar(userId: String, sourcePath: String, previousAvatarUrl: String?): String = sourcePath
        }
        val authApi = object : AuthApi {
            override suspend fun login(email: String, password: String) = AuthTokens("u-1", "a-1", "r-1", 7200)
            override suspend fun refresh(refreshToken: String) = AuthTokens("u-1", "a-1", "r-1", 7200)
            override suspend fun verifyAccess(tokens: AuthTokens) = "u1@example.com"
        }
        val vault = object : SessionVault {
            var value: String? = null
            override fun read(): String? = value
            override fun write(value: String) { this.value = value }
            override fun clear() { value = null }
        }
        val store = AccountStore(
            parent = backgroundScope,
            authApi = authApi,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
        )
        runCurrent()
        assertNull(store.signInInteractive("u1@example.com", "Pass1234"))
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        val scope = checkNotNull(store.state.value?.scope)

        // 云端回读完成前本地保存了新昵称：迟到回读不得覆盖新昵称，但应正常应用云端头像。
        store.session.publishNickname(scope, "最新本地昵称")
        firstFetchGate.complete(
            RemoteProfile(
                nickname = "旧远端昵称",
                avatar = RemoteAvatar.Ready("https://cos.example/cloud.jpg?sign=1"),
            ),
        )
        runCurrent()
        assertEquals("最新本地昵称", store.state.value?.nickname)
        assertEquals("https://cos.example/cloud.jpg?sign=1", store.state.value?.avatarUrl)

        // 手动同步若头像签名不可用，不得清空已有头像。
        store.requestSync()
        secondFetchGate.complete(RemoteProfile(nickname = "远端同步昵称", avatar = RemoteAvatar.Unavailable))
        runCurrent()
        assertEquals("远端同步昵称", store.state.value?.nickname)
        assertEquals("https://cos.example/cloud.jpg?sign=1", store.state.value?.avatarUrl)
        store.close()
    }

    @Test
    fun accountStoreHydratesNicknameAndAvatarOnLoginAndDiscardsReplacedLocalFallback() = runTest {
        var remote = RemoteProfile(
            nickname = "小满",
            avatar = RemoteAvatar.Ready("https://cos.example/a.jpg?sign=1"),
        )
        val discarded = mutableListOf<String>()
        val profileService = object : ProfileService {
            override suspend fun fetchProfile(userId: String): RemoteProfile = remote
            override suspend fun saveNickname(userId: String, nickname: String?): String? = nickname
            override suspend fun replaceAvatar(userId: String, sourcePath: String, previousAvatarUrl: String?): String = sourcePath
        }
        val authApi = object : AuthApi {
            override suspend fun login(email: String, password: String) = AuthTokens("u-1", "a-1", "r-1", 7200)
            override suspend fun refresh(refreshToken: String) = AuthTokens("u-1", "a-1", "r-1", 7200)
            override suspend fun verifyAccess(tokens: AuthTokens) = "u1@example.com"
        }
        val vault = object : SessionVault {
            var value: String? = null
            override fun read(): String? = value
            override fun write(value: String) { this.value = value }
            override fun clear() { value = null }
        }
        val store = AccountStore(
            parent = backgroundScope,
            authApi = authApi,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
            discardCachedAvatar = { discarded += it },
        )
        runCurrent()
        assertNull(store.signInInteractive("u1@example.com", "Pass1234"))
        runCurrent()
        assertEquals("小满", store.state.value?.nickname)
        assertEquals("https://cos.example/a.jpg?sign=1", store.state.value?.avatarUrl)

        // 另一端清空昵称并更换头像后，手动同步刷新本机资料。
        remote = RemoteProfile(
            nickname = null,
            avatar = RemoteAvatar.Ready("https://cos.example/b.jpg?sign=2"),
        )
        store.requestSync()
        runCurrent()
        assertNull(store.state.value?.nickname)
        assertEquals("懒人笔记", store.state.value?.timelineTitle)
        assertEquals("https://cos.example/b.jpg?sign=2", store.state.value?.avatarUrl)
        assertEquals(listOf("https://cos.example/a.jpg?sign=1"), discarded)
        store.close()
    }
}

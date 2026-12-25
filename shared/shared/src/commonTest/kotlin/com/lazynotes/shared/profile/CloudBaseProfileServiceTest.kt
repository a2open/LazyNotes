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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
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

        override fun findCached(userId: String, fileId: String): String? {
            val path = "/cache/avatars/${cachedAvatarFileName(userId, fileId)}"
            return path.takeIf { files.containsKey(it) }
        }

        override fun saveCached(userId: String, fileId: String, bytes: ByteArray): String {
            val path = "/cache/avatars/${cachedAvatarFileName(userId, fileId)}"
            files[path] = bytes
            return path
        }

        override fun discard(path: String) {
            discarded += path
            files.remove(path)
        }
    }

    @Test
    fun fetchProfileDownloadsSignedAvatarOnceAndReusesLocalCache() = runTest {
        val requests = mutableListOf<Pair<String, String?>>()
        var downloads = 0
        val httpClient = HttpClient(MockEngine { request ->
            requests += request.url.toString() to request.headers["Authorization"]
            when {
                request.url.encodedPath == "/v1/functions/userProfile" -> respond(
                    """{"access":"ACTIVE","uid":"u-1","nickname":"小满","avatarFileID":"cloud://env.b/avatars/u-1/a.jpg","avatarUrl":"https://cos.example/signed-avatar"}""",
                    HttpStatusCode.OK,
                )
                request.url.toString() == "https://cos.example/signed-avatar" -> {
                    downloads++
                    respond(jpegBytes, HttpStatusCode.OK)
                }
                else -> error("unexpected ${request.url}")
            }
        })
        val files = MemoryAvatarFileStore()
        val client = CloudBaseClient("test-env") { httpClient }
        val service = CloudBaseProfileService(
            client = client,
            tokenFor = { if (it == "u-1") "tok-1" else null },
            files = files,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        try {
            val first = service.fetchProfile("u-1")
            assertEquals("小满", first.nickname)
            val avatarPath = (first.avatar as? RemoteAvatar.Ready)?.path
            assertNotNull(avatarPath)
            assertEquals(1, downloads)
            assertContentEquals(jpegBytes, files.files[avatarPath])
            // 下载签名头像时不得附带用户 Bearer 令牌。
            assertNull(requests.last().second)

            val second = service.fetchProfile("u-1")
            assertEquals(first, second)
            assertEquals(1, downloads)
        } finally {
            client.close()
        }
    }

    @Test
    fun fetchProfileRejectsNonImageOrOversizedDownloadWithoutPoisoningCache() = runTest {
        val responses = listOf(
            "<html>error</html>".encodeToByteArray(),
            ByteArray(MAX_AVATAR_UPLOAD_BYTES * 2 + 16) { 0xff.toByte() },
        ).iterator()
        val httpClient = HttpClient(MockEngine { request ->
            when {
                request.url.encodedPath == "/v1/functions/userProfile" -> respond(
                    """{"access":"ACTIVE","uid":"u-1","nickname":"小满","avatarFileID":"cloud://env.b/avatars/u-1/a.png","avatarUrl":"https://cos.example/signed"}""",
                    HttpStatusCode.OK,
                )
                request.url.toString() == "https://cos.example/signed" -> respond(responses.next(), HttpStatusCode.OK)
                else -> error("unexpected ${request.url}")
            }
        })
        val files = MemoryAvatarFileStore()
        val client = CloudBaseClient("test-env") { httpClient }
        val service = CloudBaseProfileService(
            client = client,
            tokenFor = { "tok-1" },
            files = files,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        try {
            val badImage = service.fetchProfile("u-1")
            assertEquals(RemoteAvatar.Unavailable, badImage.avatar)
            assertTrue(files.files.isEmpty())

            val oversized = service.fetchProfile("u-1")
            assertEquals(RemoteAvatar.Unavailable, oversized.avatar)
            assertTrue(files.files.isEmpty())
        } finally {
            client.close()
        }
    }

    @Test
    fun saveNicknameAndReplaceAvatarPersistAndCleanTemporaryPickerFile() = runTest {
        val bodies = mutableListOf<String>()
        val responses = listOf(
            """{"access":"ACTIVE","uid":"u-1","nickname":"小满"}""",
            """{"access":"ACTIVE","uid":"u-1","nickname":null}""",
            """{"access":"ACTIVE","uid":"u-1","avatarFileID":"cloud://env.b/avatars/u-1/new.png"}""",
        ).iterator()
        val httpClient = HttpClient(MockEngine { request ->
            bodies += request.body.toByteArray().decodeToString()
            respond(responses.next(), HttpStatusCode.OK)
        })
        val files = MemoryAvatarFileStore().apply {
            files["/cache/avatars/picker_temp.jpg"] = jpegBytes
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

            val cachedPath = service.replaceAvatar("u-1", "/cache/avatars/picker_temp.jpg", null)
            assertTrue(cachedPath.endsWith(".png"))
            assertContentEquals(jpegBytes, files.files[cachedPath])
            assertEquals(listOf("/cache/avatars/picker_temp.jpg"), files.discarded)
            assertTrue(bodies[2].contains(""""action":"replaceAvatar""""))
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
    fun accountStoreHydratesProfileByFieldAndPreservesAvatarWhenDownloadFails() = runTest {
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
        firstFetchGate.complete(RemoteProfile(nickname = "旧远端昵称", avatar = RemoteAvatar.Ready("/cache/avatars/cloud.jpg")))
        runCurrent()
        assertEquals("最新本地昵称", store.state.value?.nickname)
        assertEquals("/cache/avatars/cloud.jpg", store.state.value?.avatarUrl)

        // 手动同步若头像下载不可用，不得清空已有本地头像。
        store.requestSync()
        secondFetchGate.complete(RemoteProfile(nickname = "远端同步昵称", avatar = RemoteAvatar.Unavailable))
        runCurrent()
        assertEquals("远端同步昵称", store.state.value?.nickname)
        assertEquals("/cache/avatars/cloud.jpg", store.state.value?.avatarUrl)
        store.close()
    }

    @Test
    fun accountStoreHydratesNicknameAndAvatarOnLoginAndDiscardsReplacedAvatarOnManualSync() = runTest {
        var remote = RemoteProfile(nickname = "小满", avatar = RemoteAvatar.Ready("/cache/avatars/a.jpg"))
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
        assertEquals("/cache/avatars/a.jpg", store.state.value?.avatarUrl)

        // 另一端清空昵称并更换头像后，手动同步刷新本机资料并回收旧头像缓存。
        remote = RemoteProfile(nickname = null, avatar = RemoteAvatar.Ready("/cache/avatars/b.jpg"))
        store.requestSync()
        runCurrent()
        assertNull(store.state.value?.nickname)
        assertEquals("懒人笔记", store.state.value?.timelineTitle)
        assertEquals("/cache/avatars/b.jpg", store.state.value?.avatarUrl)
        assertEquals(listOf("/cache/avatars/a.jpg"), discarded)
        store.close()
    }
}

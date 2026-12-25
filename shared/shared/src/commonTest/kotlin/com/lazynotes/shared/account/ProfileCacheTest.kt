package com.lazynotes.shared.account

import com.lazynotes.shared.profile.ProfileService
import com.lazynotes.shared.profile.RemoteAvatar
import com.lazynotes.shared.profile.RemoteProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileCacheTest {
    private class MemoryVault(var failClear: Boolean = false) : SessionVault {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) { this.value = value }
        override fun clear() {
            if (failClear) error("vault locked")
            value = null
        }
    }

    private class MemoryProfileStorage : ProfileSnapshotStorage {
        var raw: String? = null
        var writeCount = 0

        override fun read(): String? = raw

        override fun write(value: String) {
            writeCount++
            raw = value
        }

        override fun clear() {
            raw = null
        }
    }

    // 仅持久化远端 HTTPS 头像链接；忽略本地临时路径、跨账号与损坏快照。
    @Test
    fun codecPersistsRemoteAvatarUrlAndRejectsLocalPathMismatchOrCorruption() = runTest {
        val encoded = encodeProfileCache(
            CachedProfile(
                userId = "u-1",
                email = "  demo@example.com  ",
                nickname = "  小满  ",
                avatarUrl = "https://cos.example/a.jpg?sign=1",
            ),
        )
        val valid = assertIs<DecodeProfileResult.Valid>(decodeProfileCache(encoded, "u-1"))
        assertEquals("demo@example.com", valid.profile.email)
        assertEquals("小满", valid.profile.nickname)
        assertEquals("https://cos.example/a.jpg?sign=1", valid.profile.avatarUrl)

        // 本地临时路径不得落盘，避免跨容器失效。
        val localEncoded = encodeProfileCache(
            CachedProfile(
                userId = "u-1",
                nickname = "小满",
                avatarUrl = "/cache/avatars/picker_temp.jpg",
            ),
        )
        val decodedLocal = assertIs<DecodeProfileResult.Valid>(decodeProfileCache(localEncoded, "u-1"))
        assertEquals("小满", decodedLocal.profile.nickname)
        assertNull(decodedLocal.profile.avatarUrl)

        // 旧格式快照（仅含旧字段 avatar）解码时平滑保留昵称，头像回退为 null。
        val legacy = assertIs<DecodeProfileResult.Valid>(
            decodeProfileCache("""{"uid":"u-1","nickname":"旧版","avatar":"remote_old.jpg"}""", "u-1"),
        )
        assertEquals("旧版", legacy.profile.nickname)
        assertNull(legacy.profile.avatarUrl)

        // 跨账号 UID 不匹配与损坏 JSON 均不得复用到当前账号。
        assertIs<DecodeProfileResult.Mismatch>(decodeProfileCache(encoded, "u-2"))
        assertIs<DecodeProfileResult.Corrupted>(decodeProfileCache("{not-json", "u-1"))
        assertIs<DecodeProfileResult.Corrupted>(decodeProfileCache("""{"uid":"   "}""", "u-1"))

        // 协调器读取损坏快照时自动清理底层存储，防止下次冷启动重复解析坏数据。
        val storage = MemoryProfileStorage().apply { raw = "{corrupted" }
        val cache = ProfileCache(storage, StandardTestDispatcher(testScheduler))
        assertNull(cache.read("u-1"))
        assertNull(storage.raw)
    }

    // 登录后落盘本地资料快照；下次冷启动在网络刷新挂起前即刻回填昵称、邮箱与头像 URL，且离线仍保留。
    @Test
    fun coldStartHydratesCachedNicknameAndAvatarBeforeNetworkCompletes() = runTest {
        val vault = MemoryVault()
        val avatarUrlA = "https://cos.example/a.jpg?sign=1"
        val avatarUrlB = "https://cos.example/b.jpg?sign=2"
        val storage = MemoryProfileStorage()
        var remoteProfile = RemoteProfile(nickname = "小满", avatar = RemoteAvatar.Ready(avatarUrlA))
        val profileService = object : ProfileService {
            override suspend fun fetchProfile(userId: String): RemoteProfile = remoteProfile
            override suspend fun saveNickname(userId: String, nickname: String?): String? = nickname
            override suspend fun replaceAvatar(userId: String, sourcePath: String, previousAvatarUrl: String?): String = sourcePath
        }
        val baseAuth = object : AuthApi {
            override suspend fun login(email: String, password: String) = AuthTokens("u-1", "a-1", "r-1", 7200)
            override suspend fun refresh(refreshToken: String) = AuthTokens("u-1", "a-2", "r-2", 7200)
            override suspend fun verifyAccess(tokens: AuthTokens) = "xiaoman@example.com"
        }

        // 首次登录并修改昵称，验证活跃资料同步写入本地快照。
        val firstStore = AccountStore(
            parent = backgroundScope,
            authApi = baseAuth,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
            profileStorage = storage,
        )
        runCurrent()
        assertNull(firstStore.signInInteractive("xiaoman@example.com", "Pass1234"))
        runCurrent()
        assertEquals("小满", firstStore.state.value?.nickname)
        assertEquals(avatarUrlA, firstStore.state.value?.avatarUrl)
        val firstScope = checkNotNull(firstStore.state.value?.scope)
        firstStore.session.publishNickname(firstScope, "谷雨")
        runCurrent()
        assertNotNull(storage.raw)
        firstStore.close()

        // 下次冷启动：网络刷新挂起时，首帧导航就绪瞬间已具备上次昵称、邮箱和头像地址。
        val refreshGate = CompletableDeferred<AuthTokens>()
        val slowAuth = object : AuthApi by baseAuth {
            override suspend fun refresh(refreshToken: String) = refreshGate.await()
        }
        remoteProfile = RemoteProfile(nickname = "立夏", avatar = RemoteAvatar.Ready(avatarUrlB))
        val writesBeforeRestart = storage.writeCount
        val restored = AccountStore(
            parent = backgroundScope,
            authApi = slowAuth,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
            profileStorage = storage,
        )
        runCurrent()
        assertTrue(restored.isSessionReady)
        assertEquals(AccountAccess.Pending, restored.state.value?.access)
        assertEquals("xiaoman@example.com", restored.state.value?.email)
        assertEquals("谷雨", restored.state.value?.nickname)
        assertEquals("谷雨", restored.state.value?.timelineTitle)
        assertEquals(avatarUrlA, restored.state.value?.avatarUrl)
        assertEquals(writesBeforeRestart, storage.writeCount)

        // 联网激活并拉取云端后，静默校准为云端最新昵称与头像，并更新本地快照。
        refreshGate.complete(AuthTokens("u-1", "a-3", "r-3", 7200))
        runCurrent()
        assertEquals(AccountAccess.Active, restored.state.value?.access)
        assertEquals("立夏", restored.state.value?.nickname)
        assertEquals(avatarUrlB, restored.state.value?.avatarUrl)
        val verifier = ProfileCache(storage, StandardTestDispatcher(testScheduler))
        assertEquals("立夏", verifier.read("u-1")?.nickname)
        assertEquals(avatarUrlB, verifier.read("u-1")?.avatarUrl)
        restored.close()

        // 离线冷启动（刷新网络故障）：保持 Pending 但继续展示缓存昵称与头像。
        val offlineAuth = object : AuthApi by baseAuth {
            override suspend fun refresh(refreshToken: String): AuthTokens =
                throw AuthUnavailableException("offline")
        }
        val offlineStore = AccountStore(
            parent = backgroundScope,
            authApi = offlineAuth,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
            profileStorage = storage,
        )
        runCurrent()
        assertEquals(AccountAccess.Pending, offlineStore.state.value?.access)
        assertEquals("立夏", offlineStore.state.value?.nickname)
        assertEquals(avatarUrlB, offlineStore.state.value?.avatarUrl)
        offlineStore.close()
    }

    // 退出登录、服务端拒绝或凭据清理异常时均须清理资料快照；无凭据冷启动同步清理孤儿快照。
    @Test
    fun signOutRejectionAndOrphanColdStartClearSnapshot() = runTest {
        val vault = MemoryVault()
        val storage = MemoryProfileStorage()
        val profileService = object : ProfileService {
            override suspend fun fetchProfile(userId: String) = RemoteProfile(
                nickname = "小满",
                avatar = RemoteAvatar.Ready("https://cos.example/a.jpg?sign=1"),
            )
            override suspend fun saveNickname(userId: String, nickname: String?): String? = nickname
            override suspend fun replaceAvatar(userId: String, sourcePath: String, previousAvatarUrl: String?): String = sourcePath
        }
        var rejectRefresh = false
        val authApi = object : AuthApi {
            override suspend fun login(email: String, password: String) = AuthTokens("u-1", "a-1", "r-1", 7200)
            override suspend fun refresh(refreshToken: String): AuthTokens {
                if (rejectRefresh) throw AuthRejectedException("revoked")
                return AuthTokens("u-1", "a-2", "r-2", 7200)
            }
            override suspend fun verifyAccess(tokens: AuthTokens) = "xiaoman@example.com"
        }

        // 场景 1：退出登录清空资料快照。
        val store = AccountStore(
            parent = backgroundScope,
            authApi = authApi,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
            profileStorage = storage,
        )
        runCurrent()
        assertNull(store.signInInteractive("xiaoman@example.com", "Pass1234"))
        runCurrent()
        assertNotNull(storage.raw)
        store.signOut()
        runCurrent()
        assertNull(storage.raw)
        assertNull(vault.value)

        // 场景 2：会话被服务端拒绝且安全存储清理临时报错时，仍须清理资料快照。
        assertNull(store.signInInteractive("xiaoman@example.com", "Pass1234"))
        runCurrent()
        assertNotNull(storage.raw)
        store.close()

        rejectRefresh = true
        vault.failClear = true
        val rejectedStore = AccountStore(
            parent = backgroundScope,
            authApi = authApi,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
            profileStorage = storage,
        )
        runCurrent()
        assertEquals(AccountAccess.ReauthenticationRequired, rejectedStore.state.value?.access)
        assertNull(storage.raw)
        rejectedStore.close()

        // 场景 3：无凭据冷启动发现孤儿资料快照时顺带清理。
        vault.failClear = false
        vault.clear()
        storage.raw = encodeProfileCache(
            CachedProfile(
                userId = "u-orphan",
                email = "orphan@example.com",
                nickname = "孤儿",
                avatarUrl = "https://cos.example/o.jpg?sign=1",
            ),
        )
        val guestStore = AccountStore(
            parent = backgroundScope,
            authApi = authApi,
            vault = vault,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            profileService = profileService,
            profileStorage = storage,
        )
        runCurrent()
        assertNull(guestStore.state.value)
        assertNull(storage.raw)
        guestStore.close()
    }
}

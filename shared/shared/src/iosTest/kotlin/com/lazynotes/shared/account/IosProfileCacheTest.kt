package com.lazynotes.shared.account

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSUUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IosProfileCacheTest {
    @Test
    fun profileCachePersistsMetadataRejectsMismatchAndClearsOnIos() = runTest {
        val env = "test-${NSUUID().UUIDString}"
        val uid = "u-${NSUUID().UUIDString}"
        val otherUid = "other-${NSUUID().UUIDString}"
        val storage = IosProfileSnapshotStorage(env)
        val cache = ProfileCache(storage, StandardTestDispatcher(testScheduler))
        val avatarUrl = "https://cos.example/avatars/$uid/a.jpg?sign=1"
        try {
            assertNull(cache.read(uid))
            storage.write(
                encodeProfileCache(
                    CachedProfile(
                        userId = uid,
                        email = "ios@example.com",
                        nickname = "小满",
                        avatarUrl = avatarUrl,
                    ),
                ),
            )

            val restored = ProfileCache(
                IosProfileSnapshotStorage(env),
                StandardTestDispatcher(testScheduler),
            ).read(uid)
            assertNotNull(restored)
            assertEquals("ios@example.com", restored.email)
            assertEquals("小满", restored.nickname)
            assertEquals(avatarUrl, restored.avatarUrl)

            // 跨账号 UID 不复用缓存。
            assertNull(cache.read(otherUid))

            // 损坏内容读取后自动清理。
            storage.write("{bad-json")
            assertNull(cache.read(uid))
            assertNull(storage.read())

            // 清理快照。
            storage.write("""{"uid":"$uid","nickname":"小满"}""")
            cache.clear()
            assertNull(storage.read())
        } finally {
            storage.clear()
        }
        assertNull(cache.read(uid))
    }
}

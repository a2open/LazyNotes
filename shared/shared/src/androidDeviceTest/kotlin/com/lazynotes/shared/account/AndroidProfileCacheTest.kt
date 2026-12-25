package com.lazynotes.shared.account

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AndroidProfileCacheTest {
    @Test
    fun persistsAtomicallyRecoversFromCorruptionAndClearsOnAndroid() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val env = "test-${UUID.randomUUID()}"
        val uid = "u-${UUID.randomUUID()}"
        val storage = AndroidProfileSnapshotStorage(context, env)
        val cache = ProfileCache(storage, StandardTestDispatcher(testScheduler))
        val snapshotFile = File(context.noBackupFilesDir, "com.lazynotes.profile.$env")
        val avatarUrl = "https://cos.example/avatars/$uid/a.jpg?sign=1"
        try {
            assertNull(cache.read(uid))
            storage.write(
                encodeProfileCache(
                    CachedProfile(
                        userId = uid,
                        email = "android@example.com",
                        nickname = "小满",
                        avatarUrl = avatarUrl,
                    ),
                ),
            )

            val restored = ProfileCache(
                AndroidProfileSnapshotStorage(context, env),
                StandardTestDispatcher(testScheduler),
            ).read(uid)
            assertNotNull(restored)
            assertEquals("android@example.com", restored.email)
            assertEquals("小满", restored.nickname)
            assertEquals(avatarUrl, restored.avatarUrl)

            // 非法 UTF-8 字节读取时自动清理坏文件。
            snapshotFile.writeBytes(byteArrayOf(0xff.toByte(), 0xfe.toByte()))
            assertNull(storage.read())
            assertFalse(snapshotFile.exists())

            storage.write("""{"uid":"$uid","nickname":"小满"}""")
            cache.clear()
            assertFalse(snapshotFile.exists())
        } finally {
            storage.clear()
        }
    }
}

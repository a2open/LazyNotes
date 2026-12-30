package com.lazynotes.shared.account

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlin.test.*

class AndroidSessionVaultTest {
    @Test
    fun survivesRecreationAndClearsTamperedCiphertext() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = UUID.randomUUID().toString()
        val vault = AndroidSessionVault(context, id)
        val file = File(context.noBackupFilesDir, "com.lazynotes.session.$id")
        try {
            assertNull(vault.read())
            vault.write("fake-refresh-token")
            assertFalse(file.readText().contains("fake-refresh-token"))
            val restored = AndroidSessionVault(context, id)
            assertEquals("fake-refresh-token", restored.read())
            restored.write("rotated")
            assertEquals("rotated", vault.read())
            // 密文被篡改或损坏时必须拒绝恢复并自动清理，避免冷启动永久报错。
            file.writeBytes(
                file.readBytes()
                    .apply { this[lastIndex] = (last().toInt() xor 1).toByte() }
            )
            assertNull(vault.read())
            assertFalse(file.exists())
        } finally {
            vault.clear()
        }
        assertNull(vault.read())
    }

    @Test
    fun deviceIdPersistsAcrossReadsAndRecoversFromCorruption() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.noBackupFilesDir, "test-device-id-${UUID.randomUUID()}")
        try {
            val first = readOrCreateAndroidDeviceId(file)
            assertEquals(first, readOrCreateAndroidDeviceId(file))
            // 文件损坏或被清空时自动重新生成合法标识。
            file.writeText("   ")
            val recovered = readOrCreateAndroidDeviceId(file)
            assertNotEquals(first, recovered)
            assertEquals(recovered, readOrCreateAndroidDeviceId(file))
        } finally {
            file.delete()
        }
    }
}

package com.lazynotes.shared.account

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlin.test.*

class AndroidSessionVaultTest {
    @Test
    fun survivesRecreationAndRejectsTampering() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = UUID.randomUUID().toString()
        val vault = AndroidSessionVault(context, id)
        val file = File(context.noBackupFilesDir, "com.lazynotes.session.$id")
        try {
            assertNull(vault.read())
            assertFalse(vault.clearPending)
            vault.write("fake-refresh-token")
            assertFalse(file.readText().contains("fake-refresh-token"))
            val restored = AndroidSessionVault(context, id)
            assertEquals("fake-refresh-token", restored.read())
            // 退出清理中断后，新实例必须能看到标记，且可独立清除标记。
            vault.clearPending = true
            assertTrue(restored.clearPending)
            restored.clearPending = false
            assertFalse(vault.clearPending)
            restored.write("rotated")
            assertEquals("rotated", vault.read())
            // 修改密文后必须拒绝恢复。
            file.writeBytes(file.readBytes().apply { this[lastIndex] = (last().toInt() xor 1).toByte() })
            assertFails { vault.read() }
        } finally {
            vault.clear()
            vault.clearPending = false
        }
        assertNull(vault.read())
    }
}

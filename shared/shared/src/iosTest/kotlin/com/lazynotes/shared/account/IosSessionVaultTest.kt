package com.lazynotes.shared.account

import kotlin.test.*
import platform.Foundation.NSUUID

class IosSessionVaultTest {
    @Test
    fun keychainSurvivesRecreationAndRotation() {
        val id = NSUUID().UUIDString
        val vault = IosSessionVault(id)
        try {
            assertNull(vault.read())
            assertFalse(vault.clearPending)
            vault.write("fake-refresh-token")
            val restored = IosSessionVault(id)
            assertEquals("fake-refresh-token", restored.read())
            // 退出清理中断后，新实例必须能看到标记，且可独立清除标记。
            vault.clearPending = true
            assertTrue(restored.clearPending)
            restored.clearPending = false
            assertFalse(vault.clearPending)
            restored.write("rotated")
            assertEquals("rotated", vault.read())
        } finally {
            vault.clear()
            vault.clearPending = false
        }
        assertNull(vault.read())
    }
}

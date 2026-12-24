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
            vault.write("fake-refresh-token")
            val restored = IosSessionVault(id)
            assertEquals("fake-refresh-token", restored.read())
            restored.write("rotated")
            assertEquals("rotated", vault.read())
        } finally {
            vault.clear()
        }
        assertNull(vault.read())
    }
}

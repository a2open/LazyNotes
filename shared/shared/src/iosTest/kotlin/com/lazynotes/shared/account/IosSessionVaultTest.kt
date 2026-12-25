@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import kotlin.test.*
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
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

    @Test
    fun deviceIdPersistsAcrossReads() {
        val path = "${NSTemporaryDirectory()}test-device-id-${NSUUID().UUIDString}"
        try {
            val first = readOrCreateIosDeviceId(path)
            assertEquals(first, readOrCreateIosDeviceId(path))
        } finally {
            NSFileManager.defaultManager.removeItemAtPath(path, error = null)
        }
    }
}

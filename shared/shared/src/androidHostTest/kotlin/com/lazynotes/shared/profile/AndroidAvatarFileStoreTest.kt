package com.lazynotes.shared.profile

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidAvatarFileStoreTest {
    private val jpegBytes =
        byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe0.toByte(), 1, 2)

    // 验证 AndroidAvatarFileStore 仅读取并安全清理临时头像目录内文件，不误删外部文件并忽略网络 URL。
    @Test
    fun readsTempFileAndDiscardsOnlyTempDirectoryFiles() {
        val root = Files.createTempDirectory("lazynotes-avatar-test").toFile()
        val tempDir = File(root, "cache/avatars").apply { mkdirs() }
        val externalDir = File(root, "external").apply { mkdirs() }
        val store = AndroidAvatarFileStore(tempDirProvider = { tempDir })
        try {
            val tempFile = File(tempDir, "picker_temp.jpg").apply { writeBytes(jpegBytes) }
            val externalFile = File(externalDir, "keep.jpg").apply { writeBytes(jpegBytes) }

            assertContentEquals(jpegBytes, store.readBytes(tempFile.absolutePath, maxBytes = 1024))

            // discard 仅删除临时头像目录内文件，忽略外部文件与远程 URL。
            store.discard(tempFile.absolutePath)
            store.discard(externalFile.absolutePath)
            store.discard("https://cos.example/avatar.jpg?sign=1")
            assertFalse(tempFile.exists())
            assertTrue(externalFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }
}

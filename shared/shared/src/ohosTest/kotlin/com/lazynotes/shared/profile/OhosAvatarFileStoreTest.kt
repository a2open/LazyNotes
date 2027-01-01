@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.profile

import kotlinx.cinterop.toKString
import platform.posix.F_OK
import platform.posix.access
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fputs
import platform.posix.getenv
import platform.posix.mkdir
import platform.posix.rmdir
import platform.posix.unlink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.uuid.Uuid

/** 独立临时目录验证大小边界和文件归属，避免访问相册或实际头像。 */
class OhosAvatarFileStoreTest {
    @Test
    fun readsBoundedThumbnailAndIgnoresOtherFiles() {
        val tmp = getenv("TMPDIR")?.toKString() ?: "/data/local/tmp"
        val root = "$tmp/" + Uuid.random()
        val folder = "$root/avatars"
        val avatar = "$folder/avatar_test.jpg"
        val original = "$root/avatar_original.jpg"
        val files = OhosAvatarFileStore(root)
        check(mkdir(root, 0x1c0u) == 0)
        try {
            check(mkdir(folder, 0x1c0u) == 0)
            for (path in listOf(avatar, original)) {
                val file = checkNotNull(fopen(path, "wb"))
                fputs("jpeg", file)
                check(fclose(file) == 0)
            }
            assertEquals("jpeg", files.readBytes(avatar, 4).decodeToString())
            assertFailsWith<IllegalArgumentException> { files.readBytes(avatar, 3) }
            for (path in listOf(original, "$folder/../avatar_original.jpg", "https://a/b.jpg")) {
                assertFailsWith<IllegalArgumentException> { files.readBytes(path, 4) }
                files.discard(path)
            }
            assertEquals(0, access(original, F_OK))
            files.discard(avatar)
            assertNotEquals(0, access(avatar, F_OK))
            assertFailsWith<IllegalStateException> { files.readBytes(avatar, 4) }
        } finally {
            unlink(avatar)
            unlink(original)
            rmdir(folder)
            rmdir(root)
        }
    }
}

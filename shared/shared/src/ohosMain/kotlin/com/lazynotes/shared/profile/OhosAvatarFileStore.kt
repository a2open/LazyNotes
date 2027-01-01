@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.profile

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell
import platform.posix.unlink

/** 只处理选图器生成的应用私有缩略图，网络地址、原图和其他缓存均不归此处管理。 */
internal class OhosAvatarFileStore(cacheDir: String) : AvatarFileStore {
    private val directory = "$cacheDir/avatars"

    private fun owns(path: String): Boolean =
        path.substringBeforeLast('/') == directory &&
            path.substringAfterLast('/').startsWith("avatar_") &&
            path.endsWith(".jpg") && '\u0000' !in path

    override fun readBytes(path: String, maxBytes: Int): ByteArray {
        require(owns(path)) { "头像不在临时目录" }
        val file = checkNotNull(fopen(path, "rb")) { "头像文件不存在" }
        try {
            check(fseek(file, 0, SEEK_END) == 0)
            val length = ftell(file)
            require(length in 1L..maxBytes.toLong()) { "头像文件大小超出限制" }
            check(fseek(file, 0, SEEK_SET) == 0)
            val bytes = ByteArray(length.toInt())
            bytes.usePinned {
                check(fread(it.addressOf(0), 1uL, length.toULong(), file) == length.toULong())
            }
            return bytes
        } finally {
            fclose(file)
        }
    }

    override fun discard(path: String) {
        if (owns(path)) unlink(path)
    }
}

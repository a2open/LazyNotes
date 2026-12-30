@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.posix.memcpy

/** 解析 `Application Support/LazyNotes`（及可选子目录），按需创建并标记不参与 iCloud 备份。 */
internal fun iosAppSupportDirectory(
    subpath: String? = null,
    create: Boolean,
    excludeFromBackup: Boolean = false,
): String? {
    val files = NSFileManager.defaultManager
    val root = files.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = create,
        error = null,
    )?.path ?: return null
    val directory = if (subpath == null) "$root/LazyNotes" else "$root/LazyNotes/$subpath"
    if (create) {
        check(files.createDirectoryAtPath(directory, true, null, null)) { "无法创建应用支持目录" }
        if (excludeFromBackup) {
            NSURL.fileURLWithPath(directory)
                .setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
        }
    }
    return directory
}

/** 将非空且未超限的 [NSData] 复制为 [ByteArray]；空数据、空指针或超出 [maxBytes] 返回 null。 */
internal fun nsDataToByteArray(data: NSData, maxBytes: Int = Int.MAX_VALUE): ByteArray? {
    val length = data.length
    if (length == 0UL || length > maxBytes.toULong()) return null
    val pointer = data.bytes ?: return null
    val bytes = ByteArray(length.toInt())
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), pointer, length)
    }
    return bytes
}

/** 以严格 UTF-8 解码 [NSData]，空数据、超限或编码损坏均返回 null。 */
internal fun decodeIosUtf8Data(data: NSData, maxBytes: Int): String? {
    val bytes = nsDataToByteArray(data, maxBytes) ?: return null
    return runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
}

/** 原子写入文件并在成功后按需标记排除 iCloud 备份。 */
internal fun writeIosAtomicFile(
    path: String,
    bytes: ByteArray,
    excludeFromBackup: Boolean = true,
): Boolean {
    val data = bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
    }
    if (!data.writeToFile(path, atomically = true)) return false
    if (excludeFromBackup) {
        NSURL.fileURLWithPath(path)
            .setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    }
    return true
}

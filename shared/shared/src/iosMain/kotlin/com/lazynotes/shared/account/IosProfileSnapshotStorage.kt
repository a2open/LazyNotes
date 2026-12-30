@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import com.lazynotes.shared.decodeIosUtf8Data
import com.lazynotes.shared.iosAppSupportDirectory
import com.lazynotes.shared.writeIosAtomicFile
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.dataWithContentsOfFile

/**
 * iOS 个人资料本地快照原始文本存储。
 * 存放在 `Application Support/LazyNotes/` 并标记不参与 iCloud 备份，避免系统清理 `Caches` 导致冷启动失效。
 */
internal class IosProfileSnapshotStorage(
    private val environment: String,
) : ProfileSnapshotStorage {
    override fun read(): String? {
        val path = cacheFilePath(create = false) ?: return null
        val data = NSData.dataWithContentsOfFile(path) ?: return null
        val raw = decodeIosUtf8Data(data, MAX_PROFILE_SNAPSHOT_BYTES)
        if (raw == null) {
            clearQuietly()
            return null
        }
        return raw
    }

    override fun write(value: String) {
        val path =
            checkNotNull(cacheFilePath(create = true)) { "无法获取 Application Support 目录" }
        check(writeIosAtomicFile(path, value.encodeToByteArray(), excludeFromBackup = true)) {
            "无法写入个人资料缓存"
        }
    }

    override fun clear() {
        val path = cacheFilePath(create = false) ?: return
        val files = NSFileManager.defaultManager
        if (files.fileExistsAtPath(path)) {
            files.removeItemAtPath(path, null)
        }
    }

    private fun cacheFilePath(create: Boolean): String? {
        val directory = iosAppSupportDirectory(create = create) ?: return null
        return "$directory/profile-$environment.json"
    }

    private fun clearQuietly() {
        try {
            clear()
        } catch (_: Exception) {
        }
    }
}

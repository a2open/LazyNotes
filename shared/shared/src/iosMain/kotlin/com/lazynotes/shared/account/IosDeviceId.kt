@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy
import kotlin.uuid.Uuid

private val iosDeviceIdMutex = Mutex()
private var cachedIosDeviceId: String? = null
private const val DEVICE_ID_FILE_NAME = "device-id"
private val DEVICE_ID_PATTERN = Regex("[A-Za-z0-9_-]{8,128}")

/**
 * 读取或生成当前 iOS 设备的稳定标识，用于 CloudBase 认证请求头 `x-device-id` 隔离多端会话。
 * 存放在 `Application Support/LazyNotes/` 并标记不参与 iCloud 备份，且不随退出账号删除。
 */
internal suspend fun iosDeviceId(): String {
    cachedIosDeviceId?.let { return it }
    return iosDeviceIdMutex.withLock {
        cachedIosDeviceId?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            readOrCreateIosDeviceId(iosDeviceIdPath())
        }.also { cachedIosDeviceId = it }
    }
}

private fun iosDeviceIdPath(): String {
    val files = NSFileManager.defaultManager
    val root = checkNotNull(
        files.URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )?.path,
    ) { "无法获取 Application Support 目录" }
    val directory = "$root/LazyNotes"
    check(files.createDirectoryAtPath(directory, true, null, null)) { "无法创建设备标识目录" }
    return "$directory/$DEVICE_ID_FILE_NAME"
}

internal fun readOrCreateIosDeviceId(path: String): String {
    val existing = readUtf8File(path)?.trim()
    if (existing != null && DEVICE_ID_PATTERN.matches(existing)) return existing

    val created = Uuid.random().toString()
    val bytes = created.encodeToByteArray()
    val data = bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
    }
    check(data.writeToFile(path, atomically = true)) { "无法持久化设备标识" }
    // 排除设备云备份，防止换机恢复备份后与旧设备共用同一个 x-device-id 互相顶号。
    NSURL.fileURLWithPath(path).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    return created
}

private fun readUtf8File(path: String): String? {
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    val size = data.length.toInt()
    if (size <= 0) return null
    val bytes = ByteArray(size)
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), data.bytes, data.length)
    }
    return runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
}

package com.lazynotes.shared.account

import com.lazynotes.shared.decodeIosUtf8Data
import com.lazynotes.shared.iosAppSupportDirectory
import com.lazynotes.shared.writeIosAtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import kotlin.uuid.Uuid

private val iosDeviceIdMutex = Mutex()
private var cachedIosDeviceId: String? = null
private const val DEVICE_ID_FILE_NAME = "device-id"
private const val MAX_DEVICE_ID_BYTES = 1024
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
    val directory =
        checkNotNull(iosAppSupportDirectory(create = true)) { "无法获取 Application Support 目录" }
    return "$directory/$DEVICE_ID_FILE_NAME"
}

internal fun readOrCreateIosDeviceId(path: String): String {
    val existing = NSData.dataWithContentsOfFile(path)
        ?.let { decodeIosUtf8Data(it, MAX_DEVICE_ID_BYTES) }
        ?.trim()
    if (existing != null && DEVICE_ID_PATTERN.matches(existing)) return existing

    val created = Uuid.random().toString()
    // 排除设备云备份，防止换机恢复备份后与旧设备共用同一个 x-device-id 互相顶号。
    check(
        writeIosAtomicFile(
            path,
            created.encodeToByteArray(),
            excludeFromBackup = true
        )
    ) { "无法持久化设备标识" }
    return created
}

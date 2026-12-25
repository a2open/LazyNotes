package com.lazynotes.shared.account

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import kotlin.uuid.Uuid

private val androidDeviceIdMutex = Mutex()
private var cachedAndroidDeviceId: String? = null
private const val DEVICE_ID_FILE_NAME = "com.lazynotes.device_id"
private val DEVICE_ID_PATTERN = Regex("[A-Za-z0-9_-]{8,128}")

/**
 * 读取或生成当前 Android 设备的稳定标识，用于 CloudBase 认证请求头 `x-device-id` 隔离多端会话。
 * 存放在 `noBackupFilesDir` 避免随云备份迁移到其他设备，且不随退出账号删除。
 */
internal suspend fun androidDeviceId(context: Context): String {
    cachedAndroidDeviceId?.let { return it }
    val app = context.applicationContext
    return androidDeviceIdMutex.withLock {
        cachedAndroidDeviceId?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            readOrCreateAndroidDeviceId(File(app.noBackupFilesDir, DEVICE_ID_FILE_NAME))
        }.also { cachedAndroidDeviceId = it }
    }
}

internal fun readOrCreateAndroidDeviceId(file: File): String {
    val atomic = AtomicFile(file)
    val existing = try {
        atomic.readFully().decodeToString(throwOnInvalidSequence = true).trim()
    } catch (_: FileNotFoundException) {
        null
    } catch (_: CharacterCodingException) {
        null
    }
    if (existing != null && DEVICE_ID_PATTERN.matches(existing)) return existing

    val created = Uuid.random().toString()
    file.parentFile?.mkdirs()
    val output = atomic.startWrite()
    try {
        output.write(created.encodeToByteArray())
        atomic.finishWrite(output)
    } catch (error: Exception) {
        atomic.failWrite(output)
        throw error
    }
    return created
}

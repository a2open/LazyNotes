package com.lazynotes.shared.account

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException

/**
 * Android 个人资料本地快照原始文本存储。
 * 存放在 `noBackupFilesDir` 并通过 [AtomicFile] 原子替换，不参与设备备份、不受 `cacheDir` 回收影响。
 */
internal class AndroidProfileSnapshotStorage private constructor(
    private val cacheFileProvider: () -> AtomicFile,
) : ProfileSnapshotStorage {
    constructor(context: Context, environment: String) : this(
        cacheFileProvider = {
            AtomicFile(
                File(
                    context.applicationContext.noBackupFilesDir,
                    "com.lazynotes.profile.$environment"
                )
            )
        },
    )

    internal constructor(file: File) : this(cacheFileProvider = { AtomicFile(file) })

    private val cacheFile by lazy(cacheFileProvider)

    override fun read(): String? {
        val bytes = try {
            cacheFile.readFully()
        } catch (_: FileNotFoundException) {
            return null
        }
        if (bytes.isEmpty() || bytes.size > MAX_PROFILE_SNAPSHOT_BYTES) {
            clearQuietly()
            return null
        }
        return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            clearQuietly()
            return null
        }
    }

    override fun write(value: String) {
        val bytes = value.encodeToByteArray()
        val output = cacheFile.startWrite()
        try {
            output.write(bytes)
            cacheFile.finishWrite(output)
        } catch (error: Exception) {
            cacheFile.failWrite(output)
            throw error
        }
    }

    override fun clear() {
        cacheFile.delete()
    }

    private fun clearQuietly() {
        try {
            clear()
        } catch (_: Exception) {
        }
    }
}

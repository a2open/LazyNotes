@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.posix.*

/** 仅存放展示资料。ProfileCache 在 IO 线程串行调用并校验快照所属账号。 */
internal class OhosProfileSnapshotStorage(filesDir: String, environment: String) : ProfileSnapshotStorage {
    private val path = "$filesDir/profile-$environment.json"

    override fun read(): String? {
        val input = fopen(path, "rb") ?: return null
        val bytes = ByteArray(MAX_PROFILE_SNAPSHOT_BYTES + 1)
        val count = try {
            bytes.usePinned { fread(it.addressOf(0), 1uL, bytes.size.toULong(), input) }.toInt()
                .also { check(ferror(input) == 0) }
        } finally {
            fclose(input)
        }
        if (count in 1..MAX_PROFILE_SNAPSHOT_BYTES) {
            runCatching { bytes.decodeToString(endIndex = count, throwOnInvalidSequence = true) }
                .getOrNull()?.let { return it }
        }
        clear()
        return null
    }

    override fun write(value: String) {
        val bytes = value.encodeToByteArray()
        require(bytes.size in 1..MAX_PROFILE_SNAPSHOT_BYTES)
        val temp = "$path.tmp"
        val output = checkNotNull(fopen(temp, "wb"))
        try {
            val written = try {
                bytes.usePinned { fwrite(it.addressOf(0), 1uL, bytes.size.toULong(), output) }
            } finally {
                check(fclose(output) == 0)
            }
            check(written == bytes.size.toULong() && rename(temp, path) == 0)
        } finally {
            unlink(temp)
        }
    }

    override fun clear() {
        unlink("$path.tmp")
        unlink(path)
    }
}

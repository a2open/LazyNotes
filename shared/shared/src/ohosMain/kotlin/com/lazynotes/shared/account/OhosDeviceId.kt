@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import com.lazynotes.shared.platform.ohosEnvironment
import kotlinx.cinterop.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.posix.*
import kotlin.uuid.Uuid

/** 认证客户端串行调用，首次请求时才在应用沙箱读写随机安装标识，与登录账号无关。 */
internal suspend fun ohosDeviceId(): String = withContext(Dispatchers.IO) {
    readOrCreateDeviceId("${ohosEnvironment.filesDir}/device-id")
}

internal fun readOrCreateDeviceId(path: String): String = memScoped {
    val file = fopen(path, "r")
    if (file != null) {
        try {
            val buffer = allocArray<ByteVar>(38)
            val id = fgets(buffer, 38, file)?.toKString()
            if (id != null && Uuid.parseOrNull(id) != null) return@memScoped id
        } finally {
            fclose(file)
        }
    }
    val id = Uuid.random().toString()
    val output = checkNotNull(fopen("$path.tmp", "w"))
    val written = fputs(id, output)
    check(fclose(output) == 0 && written >= 0 && rename("$path.tmp", path) == 0)
    id
}

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

/** 在真实 iOS SQLite 临时文件上执行 S01–S08 仓储契约测试，每个用例独立建库并在结束后清理目录。 */
class IosNotesTest {
    private fun verify(scenario: suspend NoteRepositoryContract.() -> Unit) = runTest {
        val files = NSFileManager.defaultManager
        val directory = "${NSTemporaryDirectory()}/${NSUUID().UUIDString}"
        check(files.createDirectoryAtPath(directory, false, null, null))
        try {
            withContext(Dispatchers.Default) {
                NoteRepositoryContract { iosNotesBuilder("$directory/$DATABASE_NAME") }.scenario()
            }
        } finally {
            check(files.removeItemAtPath(directory, null))
        }
    }

    @Test fun s01Empty() = verify { empty() }
    @Test fun s02Offline() = verify { offline() }
    @Test fun s03Text() = verify { text() }
    @Test fun s04Order() = verify { order() }
    @Test fun s05Duplicate() = verify { duplicate() }
    @Test fun s06Missing() = verify { missing() }
    @Test fun s07Observe() = verify { observe() }
    @Test fun s08Recovery() = verify { recovery() }
}

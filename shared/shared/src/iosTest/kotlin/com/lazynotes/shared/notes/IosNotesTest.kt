@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

/** 每个仓储场景使用独立的 iOS 临时库，结束后清理。 */
internal class IosNotesTest : NoteRepositoryTest() {
    // Native 测试入口可能占用主队列，使用串行调度器模拟 UI 调用。
    override val uiDispatcher = Dispatchers.Default.limitedParallelism(1)

    override suspend fun withRepository(scenario: suspend NoteRepositoryContract.() -> Unit) {
        val files = NSFileManager.defaultManager
        val directory = "${NSTemporaryDirectory()}/${NSUUID().UUIDString}"
        check(files.createDirectoryAtPath(directory, false, null, null))
        try {
            val path = "$directory/$DATABASE_NAME"
            NoteRepositoryContract(path) { iosNotesBuilder(path) }.scenario()
        } finally {
            check(files.removeItemAtPath(directory, null))
        }
    }
}

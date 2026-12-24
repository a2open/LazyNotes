@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/** 按指定绝对路径创建 Room Builder，供应用入口与临时目录测试复用。 */
internal fun iosNotesBuilder(path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = path)

private fun iosDatabasePath(): String {
    // Application Support 存放应用管理的持久数据，首次启动时目录可能尚未创建。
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
    check(files.createDirectoryAtPath(directory, true, null, null)) { "无法创建笔记目录" }
    return "$directory/$DATABASE_NAME"
}

/** 获取游客空间仓储（兼容 `::notesRepository` 函数引用）。 */
internal suspend fun notesRepository(): RoomNoteRepository = notesRepository(NoteSpace.Guest)

/** 在 `Dispatchers.IO` 上确保数据目录存在，并获取或初始化 iOS 进程级指定空间笔记仓储。 */
internal suspend fun notesRepository(space: NoteSpace): RoomNoteRepository =
    withContext(Dispatchers.IO) {
        ProcessNotes.get(space) { iosNotesBuilder(iosDatabasePath()) }
    }

/** 注销账号时清空该账号在本地库中的独立空间数据，不影响游客及其他账号。 */
internal suspend fun clearAccountNotes(userId: String) = withContext(Dispatchers.IO) {
    ProcessNotes.clearAccountSpace(userId) { iosNotesBuilder(iosDatabasePath()) }
}

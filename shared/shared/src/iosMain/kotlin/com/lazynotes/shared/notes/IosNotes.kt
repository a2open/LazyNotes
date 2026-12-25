@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.lazynotes.shared.sync.GuestMergeCoordinator
import com.lazynotes.shared.sync.RoomSyncRepository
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

private fun appNotesBuilder() = iosNotesBuilder(iosDatabasePath())

/** 获取游客空间仓储（兼容 `::notesRepository` 函数引用）。 */
internal suspend fun notesRepository(): RoomNoteRepository = notesRepository(NoteSpace.Guest)

/** 在 `Dispatchers.IO` 上确保数据目录存在，并获取或初始化 iOS 进程级指定空间笔记仓储。 */
internal suspend fun notesRepository(space: NoteSpace): RoomNoteRepository =
    withContext(Dispatchers.IO) {
        ProcessNotes.notesRepository(space, ::appNotesBuilder)
    }

/** 在 IO 线程为当前账号打开同步仓储，与笔记仓储使用同一进程库。 */
internal suspend fun syncRepository(space: NoteSpace.Account): RoomSyncRepository =
    withContext(Dispatchers.IO) {
        ProcessNotes.syncRepository(space, ::appNotesBuilder)
    }

/** 在 IO 线程基于进程级库创建游客笔记合并协调器。 */
internal suspend fun guestMergeCoordinator(
    session: com.lazynotes.shared.account.AccountSession,
): GuestMergeCoordinator = withContext(Dispatchers.IO) {
    ProcessNotes.guestMergeCoordinator(session, ::appNotesBuilder)
}

/** 注销账号时清空该账号在本地库中的独立空间数据，不影响游客及其他账号。 */
internal suspend fun clearAccountNotes(userId: String) = withContext(Dispatchers.IO) {
    ProcessNotes.clearAccountSpace(userId, ::appNotesBuilder)
}

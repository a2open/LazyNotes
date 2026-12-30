package com.lazynotes.shared.notes

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.lazynotes.shared.sync.GuestMergeCoordinator
import com.lazynotes.shared.sync.RoomSyncRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 按指定绝对路径创建 Room Builder（使用 `applicationContext` 防泄漏，测试可传入临时目录路径）。 */
internal fun androidNotesBuilder(
    context: Context,
    path: String
): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(context = context.applicationContext, name = path)

private fun appNotesBuilder(context: Context): RoomDatabase.Builder<NotesDatabase> {
    val app = context.applicationContext
    return androidNotesBuilder(app, app.getDatabasePath(DATABASE_NAME).absolutePath)
}

/** 获取游客空间仓储（兼容既有调用点）。 */
internal suspend fun notesRepository(context: Context): RoomNoteRepository =
    notesRepository(context, NoteSpace.Guest)

/** 在 `Dispatchers.IO` 上获取或初始化 Android 进程级指定空间笔记仓储。 */
internal suspend fun notesRepository(
    context: Context,
    space: NoteSpace,
): RoomNoteRepository = withContext(Dispatchers.IO) {
    ProcessNotes.notesRepository(space) { appNotesBuilder(context) }
}

/** 在 IO 线程为当前账号打开同步仓储，与笔记仓储使用同一进程库。 */
internal suspend fun syncRepository(
    context: Context,
    space: NoteSpace.Account
): RoomSyncRepository =
    withContext(Dispatchers.IO) {
        ProcessNotes.syncRepository(space) { appNotesBuilder(context) }
    }

/** 在 IO 线程基于进程级库创建游客笔记合并协调器。 */
internal suspend fun guestMergeCoordinator(
    context: Context,
    session: com.lazynotes.shared.account.AccountSession,
): GuestMergeCoordinator = withContext(Dispatchers.IO) {
    ProcessNotes.guestMergeCoordinator(session) { appNotesBuilder(context) }
}

/** 注销账号时清空该账号在本地库中的独立空间数据，不影响游客及其他账号。 */
internal suspend fun clearAccountNotes(context: Context, userId: String) =
    withContext(Dispatchers.IO) {
        ProcessNotes.clearAccountSpace(userId) { appNotesBuilder(context) }
    }

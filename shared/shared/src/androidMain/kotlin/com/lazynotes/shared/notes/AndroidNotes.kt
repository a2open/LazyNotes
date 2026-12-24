package com.lazynotes.shared.notes

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 按指定绝对路径创建 Room Builder（使用 `applicationContext` 防泄漏，测试可传入临时目录路径）。 */
internal fun androidNotesBuilder(context: Context, path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(context = context.applicationContext, name = path)

/** 获取游客空间仓储（兼容既有调用点）。 */
internal suspend fun notesRepository(context: Context): RoomNoteRepository =
    notesRepository(context, NoteSpace.Guest)

/** 在 `Dispatchers.IO` 上获取或初始化 Android 进程级指定空间笔记仓储。 */
internal suspend fun notesRepository(
    context: Context,
    space: NoteSpace,
): RoomNoteRepository = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    ProcessNotes.get(space) { androidNotesBuilder(app, app.getDatabasePath(DATABASE_NAME).absolutePath) }
}

/** 注销账号时清空该账号在本地库中的独立空间数据，不影响游客及其他账号。 */
internal suspend fun clearAccountNotes(context: Context, userId: String) = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    ProcessNotes.clearAccountSpace(userId) {
        androidNotesBuilder(app, app.getDatabasePath(DATABASE_NAME).absolutePath)
    }
}

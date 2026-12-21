package com.lazynotes.shared.notes

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 按指定绝对路径创建 Room Builder（使用 `applicationContext` 防泄漏，测试可传入临时目录路径）。 */
internal fun androidNotesBuilder(context: Context, path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(context = context.applicationContext, name = path)

/** 在 `Dispatchers.IO` 上获取或初始化 Android 进程级笔记仓储。 */
internal suspend fun notesRepository(context: Context): RoomNoteRepository = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    ProcessNotes.get { androidNotesBuilder(app, app.getDatabasePath(DATABASE_NAME).absolutePath) }
}

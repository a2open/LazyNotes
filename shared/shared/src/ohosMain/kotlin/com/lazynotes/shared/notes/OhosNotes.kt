package com.lazynotes.shared.notes

import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** 由宿主传入固定路径，独立文件测试不使用进程单例。 */
internal fun ohosNotesBuilder(path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = path)

/** 在 IO 线程初始化或复用进程数据库，仓储只访问页面创建时指定的空间。 */
internal suspend fun notesRepository(
    filesDir: String,
    space: NoteSpace,
): RoomNoteRepository = withContext(Dispatchers.IO) {
    require(filesDir.startsWith('/') && filesDir.length > 1)
    ProcessNotes.notesRepository(space) {
        ohosNotesBuilder("$filesDir/$DATABASE_NAME")
    }
}

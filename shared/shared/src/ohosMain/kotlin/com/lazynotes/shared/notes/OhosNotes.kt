package com.lazynotes.shared.notes

import androidx.room3.Room
import androidx.room3.RoomDatabase

/** 由宿主传入固定路径，独立文件测试不使用进程单例。 */
internal fun ohosNotesBuilder(path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = path)

/** 在 IO 线程上使用宿主传入的应用持久目录，复用进程内的游客数据库。 */
internal suspend fun guestNotesRepository(filesDir: String): NoteRepository {
    require(filesDir.startsWith('/') && filesDir.length > 1)
    return ProcessNotes.notesRepository(NoteSpace.Guest) {
        ohosNotesBuilder("$filesDir/$DATABASE_NAME")
    }
}

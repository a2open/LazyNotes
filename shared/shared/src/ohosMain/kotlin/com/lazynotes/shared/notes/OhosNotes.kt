package com.lazynotes.shared.notes

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.lazynotes.shared.account.ohosAccount
import com.lazynotes.shared.platform.ohosEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** 由宿主传入固定路径，独立文件测试不使用进程单例。 */
internal fun ohosNotesBuilder(path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = path)

/** 在 IO 线程初始化或复用进程数据库，仓储只访问页面创建时指定的空间。 */
internal suspend fun notesRepository(space: NoteSpace): RoomNoteRepository = withContext(Dispatchers.IO) {
    ProcessNotes.notesRepository(space) {
        ohosNotesBuilder("${ohosEnvironment.filesDir}/$DATABASE_NAME")
    }
}

/** 主线程创建页面时固定当前空间，延迟打开和失败重试都不能读取后续会话的数据。 */
internal fun currentNotesSource(): suspend () -> RoomNoteRepository {
    val space = ohosAccount.state.value.noteSpace()
    return { notesRepository(space) }
}

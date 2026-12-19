package com.lazynotes.shared.notes

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val DATABASE_NAME = "lazynotes.db"

@Database(entities = [NoteEntity::class], version = 1, exportSchema = true)
@ConstructedBy(NotesDatabaseConstructor::class)
internal abstract class NotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}

@Suppress("KotlinNoActualForExpect")
internal expect object NotesDatabaseConstructor : RoomDatabaseConstructor<NotesDatabase> {
    override fun initialize(): NotesDatabase
}

internal fun openNotesDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>,
    driver: SQLiteDriver = BundledSQLiteDriver(),
): NotesDatabase = builder.setDriver(driver).setQueryCoroutineContext(Dispatchers.IO).build()

// 进程级入口只保存成功创建的仓储。测试独立建库，关闭测试库不会影响应用。
internal object ProcessNotes {
    private val mutex = Mutex()
    private var repository: NoteRepository? = null

    suspend fun get(builder: () -> RoomDatabase.Builder<NotesDatabase>): NoteRepository =
        mutex.withLock {
            repository ?: RoomNoteRepository(openNotesDatabase(builder()).noteDao())
                .also { repository = it }
        }
}

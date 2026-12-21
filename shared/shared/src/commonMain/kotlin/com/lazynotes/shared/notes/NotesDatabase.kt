package com.lazynotes.shared.notes

import androidx.room3.AutoMigration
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

/** v2 仅新增标签与关联，不解析或修改 v1 的正文。 */
@Database(
    entities = [NoteEntity::class, TagEntity::class, NoteTagEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ConstructedBy(NotesDatabaseConstructor::class)
internal abstract class NotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}

/** Room KMP 构造入口；各平台目标的 `actual` 实现由 KSP 自动生成。 */
@Suppress("KotlinNoActualForExpect")
internal expect object NotesDatabaseConstructor : RoomDatabaseConstructor<NotesDatabase> {
    override fun initialize(): NotesDatabase
}

/** 统一使用 BundledSQLiteDriver，并将查询上下文固定到 `Dispatchers.IO`。 */
internal fun openNotesDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>,
    driver: SQLiteDriver = BundledSQLiteDriver(),
): NotesDatabase = builder.setDriver(driver).setQueryCoroutineContext(Dispatchers.IO).build()

// 进程级入口只保存成功创建的仓储。测试独立建库，关闭测试库不会影响应用。
internal object ProcessNotes {
    private val mutex = Mutex()
    private var repository: RoomNoteRepository? = null

    /** 通过 [mutex] 串行化首次初始化，避免并发建库；创建失败时不会缓存半成品。 */
    suspend fun get(builder: () -> RoomDatabase.Builder<NotesDatabase>): RoomNoteRepository =
        mutex.withLock {
            repository ?: RoomNoteRepository(openNotesDatabase(builder()))
                .also { repository = it }
        }
}

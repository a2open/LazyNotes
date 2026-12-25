package com.lazynotes.shared.notes

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.Migration
import androidx.room3.withWriteTransaction
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val DATABASE_NAME = "lazynotes.db"

/**
 * v4 按原始 ID 保存同名标签。v3 只需调整名称索引，保留笔记、关联和待发队列。
 */
@Database(
    entities = [
        NoteEntity::class,
        TagEntity::class,
        NoteTagEntity::class,
        SyncOperationEntity::class,
        SyncTombstoneEntity::class,
        MergeBatchEntity::class,
        MergeItemEntity::class,
        SyncCursorEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@ConstructedBy(NotesDatabaseConstructor::class)
internal abstract class NotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun syncDao(): SyncDao
}

/** Room KMP 构造入口；各平台目标的 `actual` 实现由 KSP 自动生成。 */
@Suppress("KotlinNoActualForExpect")
internal expect object NotesDatabaseConstructor : RoomDatabaseConstructor<NotesDatabase> {
    override fun initialize(): NotesDatabase
}

// 只替换名称索引，避免重建 tags 时触及带级联删除的 note_tags。
private object TagIndexMigration : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("DROP INDEX index_tags_space_id_name_key")
        connection.execSQL("CREATE INDEX index_tags_space_id_name_key_id ON tags(space_id, name_key, id)")
    }
}

/** 统一使用 BundledSQLiteDriver，并将查询上下文固定到 `Dispatchers.IO`。 */
internal fun openNotesDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>,
    driver: SQLiteDriver = BundledSQLiteDriver(),
): NotesDatabase = builder
    .setDriver(driver)
    .setQueryCoroutineContext(Dispatchers.IO)
    .addMigrations(TagIndexMigration)
    // 仅未提供迁移路径的早期开发库沿用重建策略。
    .fallbackToDestructiveMigration(dropAllTables = true)
    .build()

/** 两类仓储共用进程库，任一入口都可先初始化。测试独立建库，不占用进程实例。 */
internal object ProcessNotes {
    private val mutex = Mutex()
    private var database: NotesDatabase? = null
    private val noteRepositories = mutableMapOf<String, RoomNoteRepository>()

    // 调用方持有 mutex，只有建库成功才缓存，首次打开失败时允许后续调用重试。
    private fun databaseLocked(builder: () -> RoomDatabase.Builder<NotesDatabase>): NotesDatabase =
        database ?: openNotesDatabase(builder()).also { database = it }

    /** 页面按空间复用笔记仓储，游客和各账号互相隔离。 */
    suspend fun notesRepository(
        space: NoteSpace,
        builder: () -> RoomDatabase.Builder<NotesDatabase>,
    ): RoomNoteRepository = mutex.withLock {
        noteRepositories.getOrPut(space.spaceId) { RoomNoteRepository(databaseLocked(builder), space) }
    }

    /** 同步任务只接受账号空间，按需创建仓储，无需先打开笔记页面。 */
    suspend fun syncRepository(
        space: NoteSpace.Account,
        builder: () -> RoomDatabase.Builder<NotesDatabase>,
    ): RoomSyncRepository = mutex.withLock {
        RoomSyncRepository(databaseLocked(builder), space)
    }

    /** 基于进程级数据库创建游客笔记合并协调器，与页面和同步共用同一库实例。 */
    suspend fun guestMergeCoordinator(
        session: com.lazynotes.shared.account.AccountSession,
        builder: () -> RoomDatabase.Builder<NotesDatabase>,
    ): GuestMergeCoordinator = mutex.withLock {
        GuestMergeCoordinator(databaseLocked(builder), session)
    }

    /** 注销账号时在单事务内清空该账号空间在本地库中的全部笔记、标签与同步元数据，不影响游客或其他账号。 */
    suspend fun clearAccountSpace(
        userId: String,
        builder: () -> RoomDatabase.Builder<NotesDatabase>,
    ) {
        val space = NoteSpace.Account(userId)
        val db = mutex.withLock {
            noteRepositories.remove(space.spaceId)
            databaseLocked(builder)
        }
        db.clearAccountSpace(space)
    }
}

/** 注销清理与同步进度一起提交，避免重启后上传已清空的账号内容。关联和批次明细由外键级联删除。 */
internal suspend fun NotesDatabase.clearAccountSpace(space: NoteSpace.Account) {
    withWriteTransaction {
        noteDao().clearSpaceNotes(space.spaceId)
        noteDao().clearSpaceTags(space.spaceId)
        syncDao().clearOperations(space.spaceId)
        syncDao().clearTombstones(space.spaceId)
        syncDao().clearMergeBatches(space.spaceId)
        syncDao().clearCursor(space.spaceId)
    }
}

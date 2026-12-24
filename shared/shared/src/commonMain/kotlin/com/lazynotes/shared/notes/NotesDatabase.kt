package com.lazynotes.shared.notes

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.withWriteTransaction
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val DATABASE_NAME = "lazynotes.db"

/**
 * v3 单库多空间与同步持久化表结构。
 * 应用尚未上架，开发期采用破坏性重建（[openNotesDatabase] 中开启），正式发布前锁定 schema 并关闭重建。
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
    version = 3,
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

/** 统一使用 BundledSQLiteDriver，并将查询上下文固定到 `Dispatchers.IO`。 */
internal fun openNotesDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>,
    driver: SQLiteDriver = BundledSQLiteDriver(),
): NotesDatabase = builder
    .setDriver(driver)
    .setQueryCoroutineContext(Dispatchers.IO)
    // 开发期未上架，从旧版结构直接清空重建干净 v3 单库；v1.0 上架前移除此配置并锁定迁移。
    .fallbackToDestructiveMigration(dropAllTables = true)
    .build()

// 进程级入口只保存成功创建的数据库实例，并按空间返回隔离仓储。测试独立建库，关闭测试库不会影响应用。
internal object ProcessNotes {
    private val mutex = Mutex()
    private var database: NotesDatabase? = null
    private val repositories = mutableMapOf<String, RoomNoteRepository>()

    /** 通过 [mutex] 串行化首次初始化，避免并发建库；创建失败时不会缓存半成品。 */
    suspend fun get(
        space: NoteSpace = NoteSpace.Guest,
        builder: () -> RoomDatabase.Builder<NotesDatabase>,
    ): RoomNoteRepository = mutex.withLock {
        val db = database ?: openNotesDatabase(builder()).also { database = it }
        repositories.getOrPut(space.spaceId) { RoomNoteRepository(db, space) }
    }

    /** 注销账号时在单事务内清空该账号空间在本地库中的全部笔记、标签与同步元数据，不影响游客或其他账号。 */
    suspend fun clearAccountSpace(
        userId: String,
        builder: () -> RoomDatabase.Builder<NotesDatabase>,
    ) {
        val space = NoteSpace.Account(userId)
        val db = mutex.withLock {
            repositories.remove(space.spaceId)
            database ?: openNotesDatabase(builder()).also { database = it }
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

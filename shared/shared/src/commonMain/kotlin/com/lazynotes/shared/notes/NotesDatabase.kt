package com.lazynotes.shared.notes

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.withWriteTransaction
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.lazynotes.shared.sync.GuestMergeCoordinator
import com.lazynotes.shared.sync.RoomSyncRepository
import com.lazynotes.shared.sync.SyncCursorEntity
import com.lazynotes.shared.sync.SyncDao
import com.lazynotes.shared.sync.SyncOperationEntity
import com.lazynotes.shared.sync.SyncTombstoneEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val DATABASE_NAME = "lazynotes.db"

/**
 * v5 单库多空间与同步持久化表结构（6 张表：业务 3 张 + 同步队列/墓碑/游标 3 张）。
 * 应用尚未上架，开发阶段不做迁移，采用破坏性重建（[openNotesDatabase] 中开启）。
 */
@Database(
    entities = [
        NoteEntity::class,
        TagEntity::class,
        NoteTagEntity::class,
        SyncOperationEntity::class,
        SyncTombstoneEntity::class,
        SyncCursorEntity::class,
    ],
    version = 5,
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
    // 开发阶段未上架，不做数据迁移，版本变化时直接清空重建。
    .fallbackToDestructiveMigration(dropAllTables = true)
    .build()

/** 两类仓储共用进程库，任一入口都可先初始化。测试独立建库，不占用进程实例。 */
internal object ProcessNotes {
    private val mutex = Mutex()
    private var database: NotesDatabase? = null

    // 调用方持有 mutex，只有建库成功才缓存，首次打开失败时允许后续调用重试。
    private fun databaseLocked(builder: () -> RoomDatabase.Builder<NotesDatabase>): NotesDatabase =
        database ?: openNotesDatabase(builder()).also { database = it }

    /** 按空间创建轻量笔记仓储，与同步仓储共用同一进程数据库。 */
    suspend fun notesRepository(
        space: NoteSpace,
        builder: () -> RoomDatabase.Builder<NotesDatabase>,
    ): RoomNoteRepository = mutex.withLock {
        RoomNoteRepository(databaseLocked(builder), space)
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
        val db = mutex.withLock { databaseLocked(builder) }
        db.clearAccountSpace(space)
    }
}

/** 注销清理与同步进度一起提交，避免重启后上传已清空的账号内容。关联行由外键级联删除。 */
internal suspend fun NotesDatabase.clearAccountSpace(space: NoteSpace.Account) {
    withWriteTransaction {
        noteDao().clearSpaceNotes(space.spaceId)
        noteDao().clearSpaceTags(space.spaceId)
        syncDao().clearOperations(space.spaceId)
        syncDao().clearTombstones(space.spaceId)
        syncDao().clearCursor(space.spaceId)
    }
}

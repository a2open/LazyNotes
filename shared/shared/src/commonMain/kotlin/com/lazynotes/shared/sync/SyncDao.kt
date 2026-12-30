package com.lazynotes.shared.sync

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/** 同步队列、删除标记与拉取游标的持久化 DAO，全部读写均强制限定 `space_id`。 */
@Dao
internal interface SyncDao {
    /** 拉取时只判断是否存在本地版本，不加载队列正文。 */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM sync_operations WHERE space_id = :spaceId " +
            "AND entity_type = :type AND entity_id = :id)",
    )
    suspend fun hasOperation(spaceId: String, type: String, id: String): Boolean

    /** 队首变化才唤醒，发送和失败状态变更不会打断退避。 */
    @Query("SELECT op_id FROM sync_operations WHERE space_id = :spaceId ORDER BY queue_seq LIMIT 1")
    fun observeHead(spaceId: String): Flow<String?>

    /** 拒绝版本可能长期占据队首，新增操作通过队尾变化唤醒。 */
    @Query("SELECT op_id FROM sync_operations WHERE space_id = :spaceId ORDER BY queue_seq DESC LIMIT 1")
    fun observeTail(spaceId: String): Flow<String?>

    /** 普通路径只读取队首。 */
    @Query("SELECT * FROM sync_operations WHERE space_id = :spaceId ORDER BY queue_seq LIMIT 1")
    suspend fun head(spaceId: String): SyncOperationEntity?

    /** 仅允许在首次派发前移除已永久删除的标签引用。 */
    @Query(
        "UPDATE sync_operations SET payload_json = :payload WHERE space_id = :spaceId AND op_id = :opId " +
            "AND attempts = 0 AND status = 'PENDING' AND entity_type = 'NOTE' AND action = 'UPSERT'",
    )
    suspend fun updateUnsentNote(spaceId: String, opId: String, payload: String): Int

    /** 登记新的待同步操作。 */
    @Insert
    suspend fun enqueue(operation: SyncOperationEntity)

    /** 读取当前空间的全部待发、发送中与失败操作（按入队顺序）。 */
    @Query("SELECT * FROM sync_operations WHERE space_id = :spaceId ORDER BY queue_seq ASC")
    suspend fun listOperations(spaceId: String): List<SyncOperationEntity>

    /** 按入队顺序读取当前空间可立即发送的操作，直接命中 `(space_id, status, queue_seq)` 联合索引。 */
    @Query("SELECT * FROM sync_operations WHERE space_id = :spaceId AND status = 'PENDING' ORDER BY queue_seq ASC")
    suspend fun listPendingOperations(spaceId: String): List<SyncOperationEntity>

    /** 按空间与操作 ID 精确读取单条待同步记录，供回执确认时校验操作类型与目标对象。 */
    @Query("SELECT * FROM sync_operations WHERE space_id = :spaceId AND op_id = :opId")
    suspend fun findOperation(spaceId: String, opId: String): SyncOperationEntity?

    /** 按对象读取该空间内的待同步操作，供单对象顺序发送与测试断言。 */
    @Query(
        "SELECT * FROM sync_operations WHERE space_id = :spaceId AND entity_type = :entityType " +
            "AND entity_id = :entityId ORDER BY queue_seq ASC",
    )
    suspend fun operationsForEntity(
        spaceId: String,
        entityType: String,
        entityId: String,
    ): List<SyncOperationEntity>

    /** 重试期间保留已失败标识，收到回执后才移除。首次上传不显示。 */
    @Query(
        "SELECT DISTINCT entity_id FROM sync_operations WHERE space_id = :spaceId " +
            "AND entity_type = 'NOTE' AND action = 'UPSERT' " +
            "AND (status IN ('FAILED', 'REJECTED', 'CONFLICT') OR (status = 'IN_FLIGHT' AND attempts > 1)) " +
            "UNION SELECT nt.note_id FROM note_tags nt JOIN sync_operations op " +
            "ON op.space_id = nt.space_id AND op.entity_id = nt.tag_id " +
            "WHERE nt.space_id = :spaceId AND op.entity_type = 'TAG' AND op.status IN ('REJECTED', 'CONFLICT')",
    )
    fun observeFailedNotes(spaceId: String): Flow<List<String>>

    /** 已隔离的操作仍需提示，不能在拉取完成后误报同步成功。 */
    @Query(
        "SELECT status FROM sync_operations WHERE space_id = :spaceId AND status IN ('CONFLICT', 'REJECTED') " +
            "ORDER BY status LIMIT 1",
    )
    suspend fun rejectionStatus(spaceId: String): String?

    /** 观察当前空间的失败操作数量，供个人主页同步状态展示。 */
    @Query("SELECT COUNT(*) FROM sync_operations WHERE space_id = :spaceId AND status IN ('FAILED', 'REJECTED', 'CONFLICT')")
    fun observeFailedCount(spaceId: String): Flow<Int>

    /** 进程重启时将残留的 IN_FLIGHT 操作复位为 PENDING，沿用原 op_id 重试。 */
    @Query("UPDATE sync_operations SET status = 'PENDING' WHERE space_id = :spaceId AND status = 'IN_FLIGHT'")
    suspend fun recoverInFlight(spaceId: String): Int

    /** 标记待发或失败操作进入发送中并累加尝试次数；已在发送中时返回 0 防止并发重复派发。 */
    @Query(
        "UPDATE sync_operations SET status = 'IN_FLIGHT', attempts = attempts + 1 " +
            "WHERE space_id = :spaceId AND op_id = :opId AND status IN ('PENDING', 'FAILED')",
    )
    suspend fun markInFlight(spaceId: String, opId: String): Int

    /** 标记指定操作失败，保留原 op_id 与载荷供后续重试。 */
    @Query("UPDATE sync_operations SET status = 'FAILED' WHERE space_id = :spaceId AND op_id = :opId")
    suspend fun markFailed(spaceId: String, opId: String): Int

    /** 只处理当前在途版本，忽略本地已删除操作的迟到拒绝。 */
    @Query("UPDATE sync_operations SET status = :status WHERE space_id = :spaceId AND op_id = :opId AND status = 'IN_FLIGHT'")
    suspend fun markRejected(spaceId: String, opId: String, status: String)

    /** 修正版确认后才移除该对象更早的拒绝版本。 */
    @Query(
        "DELETE FROM sync_operations WHERE space_id = :spaceId AND entity_type = :type AND entity_id = :id " +
            "AND status IN ('REJECTED', 'CONFLICT') AND queue_seq < :seq",
    )
    suspend fun clearRejected(spaceId: String, type: String, id: String, seq: Long)

    /** 仅删除精确匹配的已确认操作；同对象更高修订号的后续操作保持不变。 */
    @Query("DELETE FROM sync_operations WHERE space_id = :spaceId AND op_id = :opId")
    suspend fun deleteOperation(spaceId: String, opId: String): Int

    /** 永久删除对象时移除其全部旧 UPSERT（包括发送中和失败的操作），确保队列中不残留已删正文。 */
    @Query(
        "DELETE FROM sync_operations WHERE space_id = :spaceId AND entity_type = :entityType " +
            "AND entity_id = :entityId AND action = 'UPSERT'",
    )
    suspend fun purgeUpserts(spaceId: String, entityType: String, entityId: String): Int

    /** 写入或更新不可逆删除标记。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTombstone(tombstone: SyncTombstoneEntity)

    /** 检查对象是否已存在删除标记，防止迟到回执或旧事件重建已删记录。 */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM sync_tombstones WHERE space_id = :spaceId " +
            "AND entity_type = :entityType AND entity_id = :entityId)",
    )
    suspend fun isTombstoned(spaceId: String, entityType: String, entityId: String): Boolean

    /** 读取指定对象的删除标记，供断言与版本核对。 */
    @Query(
        "SELECT * FROM sync_tombstones WHERE space_id = :spaceId " +
            "AND entity_type = :entityType AND entity_id = :entityId",
    )
    suspend fun findTombstone(
        spaceId: String,
        entityType: String,
        entityId: String
    ): SyncTombstoneEntity?

    /** 回写服务端确认后的删除序号。 */
    @Query(
        "UPDATE sync_tombstones SET server_seq = :serverSeq WHERE space_id = :spaceId " +
            "AND entity_type = :entityType AND entity_id = :entityId",
    )
    suspend fun updateTombstoneServerSeq(
        spaceId: String,
        entityType: String,
        entityId: String,
        serverSeq: Long,
    ): Int

    /** 读取账号当前拉取游标。 */
    @Query("SELECT * FROM sync_cursors WHERE space_id = :spaceId")
    suspend fun loadCursor(spaceId: String): SyncCursorEntity?

    /** 推进账号拉取游标（需与整页数据应用在同一事务中调用）。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCursor(cursor: SyncCursorEntity)

    /** 注销账号清理：移除该空间的全部同步队列、删除标记与游标。 */
    @Query("DELETE FROM sync_operations WHERE space_id = :spaceId")
    suspend fun clearOperations(spaceId: String)

    @Query("DELETE FROM sync_tombstones WHERE space_id = :spaceId")
    suspend fun clearTombstones(spaceId: String)

    @Query("DELETE FROM sync_cursors WHERE space_id = :spaceId")
    suspend fun clearCursor(spaceId: String)
}

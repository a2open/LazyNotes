package com.lazynotes.shared.notes

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/** 同步队列、删除标记、合并批次与拉取游标的持久化 DAO。账号数据按空间隔离，游客源占用情况跨账号共享。 */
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

    /** 失败操作也占据队首，后续编辑及依赖标签的笔记不能越过它。 */
    @Query("SELECT * FROM sync_operations WHERE space_id = :spaceId ORDER BY queue_seq LIMIT 1")
    suspend fun head(spaceId: String): SyncOperationEntity?

    /** 预览只读取可授权的源身份和版本，排除所有账号已占用的源。 */
    @Query(
        "SELECT id, local_rev AS revision, local_seq AS sequence FROM notes n WHERE space_id = 'guest' " +
            "AND NOT EXISTS (SELECT 1 FROM merge_items WHERE source_note_id = n.id AND confirmed = 0) " +
            "ORDER BY created_at_ms, local_seq",
    )
    suspend fun availableGuestSources(): List<GuestSource>

    /** 仅匹配本账号尚未确认的迁入目标。 */
    @Query(
        "SELECT i.* FROM merge_items i JOIN merge_batches b ON b.batch_id = i.batch_id " +
            "WHERE b.target_space_id = :spaceId AND i.target_note_id = :targetId AND i.confirmed = 0",
    )
    suspend fun pendingMergeTarget(spaceId: String, targetId: String): MergeItemEntity?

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
            "AND (status = 'FAILED' OR (status = 'IN_FLIGHT' AND attempts > 1))",
    )
    fun observeFailedNotes(spaceId: String): Flow<List<String>>

    /** 观察当前空间的失败操作数量，供个人主页同步状态展示。 */
    @Query("SELECT COUNT(*) FROM sync_operations WHERE space_id = :spaceId AND status = 'FAILED'")
    fun observeFailedCount(spaceId: String): Flow<Int>

    /** 进程重启时将残留的 IN_FLIGHT 操作复位为 PENDING，沿用原 op_id 重试。 */
    @Query("UPDATE sync_operations SET status = 'PENDING' WHERE space_id = :spaceId AND status = 'IN_FLIGHT'")
    suspend fun recoverInFlight(spaceId: String): Int

    /** 标记待发或失败操作进入发送中并累加尝试次数；已在发送中时返回 0 防止并发重复派发。 */
    @Query(
        "UPDATE sync_operations SET status = 'IN_FLIGHT', attempts = attempts + 1 " +
            "WHERE space_id = :spaceId AND op_id = :opId AND status != 'IN_FLIGHT'",
    )
    suspend fun markInFlight(spaceId: String, opId: String): Int

    /** 标记指定操作失败，保留原 op_id 与载荷供后续重试。 */
    @Query("UPDATE sync_operations SET status = 'FAILED' WHERE space_id = :spaceId AND op_id = :opId")
    suspend fun markFailed(spaceId: String, opId: String): Int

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
    suspend fun findTombstone(spaceId: String, entityType: String, entityId: String): SyncTombstoneEntity?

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

    /** 持久化游客合并批次头。 */
    @Insert
    suspend fun insertMergeBatch(batch: MergeBatchEntity)

    /** 持久化游客合并源记录映射。 */
    @Insert
    suspend fun insertMergeItems(items: List<MergeItemEntity>)

    /** 查询指定目标账号尚未完成的合并批次。 */
    @Query("SELECT * FROM merge_batches WHERE target_space_id = :targetSpaceId AND status != 'COMPLETED' ORDER BY created_at_ms ASC")
    suspend fun activeMergeBatches(targetSpaceId: String): List<MergeBatchEntity>

    /** 批次明细不重复存账号，读写时通过批次头限定归属，避免切号后沿用旧批次 ID。 */
    @Query(
        "SELECT * FROM merge_items WHERE batch_id = " +
            "(SELECT batch_id FROM merge_batches WHERE batch_id = :batchId AND target_space_id = :spaceId) " +
            "ORDER BY source_note_id ASC",
    )
    suspend fun mergeItems(spaceId: String, batchId: String): List<MergeItemEntity>

    /** 按目标账号与批次读取单条源映射，供确认时在同一事务中核对冻结修订号并清理游客源。 */
    @Query(
        "SELECT * FROM merge_items WHERE source_note_id = :sourceNoteId AND batch_id = " +
            "(SELECT batch_id FROM merge_batches WHERE batch_id = :batchId AND target_space_id = :spaceId)",
    )
    suspend fun findMergeItem(spaceId: String, batchId: String, sourceNoteId: String): MergeItemEntity?

    /** 判断某条游客源笔记是否被未完成的合并批次锁定（防止被其他账号重复迁入）。 */
    @Query("SELECT EXISTS(SELECT 1 FROM merge_items WHERE source_note_id = :sourceNoteId AND confirmed = 0)")
    suspend fun isSourceLockedByMerge(sourceNoteId: String): Boolean

    /** 标记批次内某条源映射已被远端确认。 */
    @Query(
        "UPDATE merge_items SET confirmed = 1 WHERE source_note_id = :sourceNoteId AND batch_id = " +
            "(SELECT batch_id FROM merge_batches WHERE batch_id = :batchId AND target_space_id = :spaceId)",
    )
    suspend fun markMergeItemConfirmed(spaceId: String, batchId: String, sourceNoteId: String): Int

    /** 未确认项仍锁定游客源，必须让批次留在恢复列表中，直到最后一项确认。 */
    @Query(
        "UPDATE merge_batches SET status = 'COMPLETED' WHERE batch_id = :batchId AND target_space_id = :spaceId " +
            "AND NOT EXISTS (SELECT 1 FROM merge_items WHERE batch_id = :batchId AND confirmed = 0)",
    )
    suspend fun markMergeBatchCompleted(spaceId: String, batchId: String): Int

    /** 读取账号当前拉取游标。 */
    @Query("SELECT * FROM sync_cursors WHERE space_id = :spaceId")
    suspend fun loadCursor(spaceId: String): SyncCursorEntity?

    /** 推进账号拉取游标（需与整页数据应用在同一事务中调用）。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCursor(cursor: SyncCursorEntity)

    /** 注销账号清理：移除该空间的全部同步队列、删除标记、合并批次与游标。 */
    @Query("DELETE FROM sync_operations WHERE space_id = :spaceId")
    suspend fun clearOperations(spaceId: String)

    @Query("DELETE FROM sync_tombstones WHERE space_id = :spaceId")
    suspend fun clearTombstones(spaceId: String)

    @Query("DELETE FROM merge_batches WHERE target_space_id = :spaceId")
    suspend fun clearMergeBatches(spaceId: String)

    @Query("DELETE FROM sync_cursors WHERE space_id = :spaceId")
    suspend fun clearCursor(spaceId: String)
}

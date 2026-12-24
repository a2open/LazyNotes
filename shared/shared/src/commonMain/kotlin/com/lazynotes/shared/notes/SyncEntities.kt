package com.lazynotes.shared.notes

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** 同步对象类型常量，用于 `sync_operations`、`sync_tombstones` 与 `sync_cursors`。 */
internal object SyncEntityType {
    const val NOTE = "NOTE"
    const val TAG = "TAG"
}

/** 同步操作动作常量。 */
internal object SyncAction {
    const val UPSERT = "UPSERT"
    const val DELETE = "DELETE"
}

/** 同步操作状态常量：进程重启后 `IN_FLIGHT` 自动恢复为 `PENDING` 并沿用原 `op_id`。 */
internal object SyncOpStatus {
    const val PENDING = "PENDING"
    const val IN_FLIGHT = "IN_FLIGHT"
    const val FAILED = "FAILED"
}

/** 游客确认合并批次状态常量。 */
internal object MergeBatchStatus {
    const val PENDING = "PENDING"
    const val COMPLETED = "COMPLETED"
}

/**
 * 持久化待同步操作队列。
 * [queueSeq] 决定本机发送顺序，避免设备时钟回拨打乱先后。[localRev] 标识单个对象的版本。
 * 每次修改生成新 [opId]，重试复用原 ID。回执只按操作确认，避免旧回执清掉同一对象的新修改。
 */
@Entity(
    tableName = "sync_operations",
    indices = [
        Index(value = ["space_id", "status", "queue_seq"]),
        Index(value = ["space_id", "entity_type", "entity_id", "local_rev"]),
        Index(value = ["op_id"], unique = true),
    ],
)
internal data class SyncOperationEntity(
    @ColumnInfo(name = "op_id") val opId: String,
    @ColumnInfo(name = "space_id") val spaceId: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val action: String,
    @ColumnInfo(name = "local_rev") val localRev: Long,
    /** 删除操作必须为 null，避免删除后在队列中残留旧正文。 */
    @ColumnInfo(name = "payload_json") val payloadJson: String?,
    val status: String = SyncOpStatus.PENDING,
    val attempts: Int = 0,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "queue_seq") val queueSeq: Long = 0,
)

/**
 * 不可逆删除标记，仅保留阻止恢复所需的最小标识与可选服务端序号，不保存已删正文。
 */
@Entity(
    tableName = "sync_tombstones",
    primaryKeys = ["space_id", "entity_type", "entity_id"],
)
internal data class SyncTombstoneEntity(
    @ColumnInfo(name = "space_id") val spaceId: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long,
    @ColumnInfo(name = "server_seq") val serverSeq: Long? = null,
)

/** 游客笔记确认合并批次头：绑定目标账号空间与批次进度，支持断点续传。 */
@Entity(
    tableName = "merge_batches",
    indices = [Index(value = ["target_space_id", "status"])],
)
internal data class MergeBatchEntity(
    @PrimaryKey @ColumnInfo(name = "batch_id") val batchId: String,
    @ColumnInfo(name = "target_space_id") val targetSpaceId: String,
    val status: String = MergeBatchStatus.PENDING,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
)

/**
 * 游客合并源记录映射：记录游客源 ID、冻结时的修订号、目标账号 ID 与远端确认进度。
 * 同一未确认源记录在批次处理中受锁定，防止被其他账号重复迁入。
 */
@Entity(
    tableName = "merge_items",
    primaryKeys = ["batch_id", "source_note_id"],
    indices = [Index(value = ["source_note_id", "confirmed"])],
    foreignKeys = [
        ForeignKey(
            entity = MergeBatchEntity::class,
            parentColumns = ["batch_id"],
            childColumns = ["batch_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class MergeItemEntity(
    @ColumnInfo(name = "batch_id") val batchId: String,
    @ColumnInfo(name = "source_note_id") val sourceNoteId: String,
    @ColumnInfo(name = "target_note_id") val targetNoteId: String,
    @ColumnInfo(name = "source_local_rev") val sourceLocalRev: Long,
    val confirmed: Boolean = false,
)

/** 每账号独立保存的增量拉取游标，需与整页远端应用在同一事务中推进。 */
@Entity(tableName = "sync_cursors")
internal data class SyncCursorEntity(
    @PrimaryKey @ColumnInfo(name = "space_id") val spaceId: String,
    @ColumnInfo(name = "last_server_seq") val lastServerSeq: Long,
    @ColumnInfo(name = "last_entity_type") val lastEntityType: String? = null,
    @ColumnInfo(name = "last_entity_id") val lastEntityId: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

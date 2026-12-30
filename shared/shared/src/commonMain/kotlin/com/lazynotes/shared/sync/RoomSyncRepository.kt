package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import androidx.room3.withWriteTransaction
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 账号空间的同步持久化仓储：管理待发操作恢复与确认、删除标记与拉取游标推进。
 * 仅接受 [NoteSpace.Account]，避免游客空间误操作同步表。
 */
internal class RoomSyncRepository(
    private val database: NotesDatabase,
    private val space: NoteSpace.Account,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val dao = database.noteDao()
    private val syncDao = database.syncDao()
    private val spaceId = space.spaceId

    fun observeHead(): Flow<String?> = syncDao.observeHead(spaceId).distinctUntilChanged()

    fun observeTail(): Flow<String?> = syncDao.observeTail(spaceId).distinctUntilChanged()

    /** 操作冲突优先于可修正的内容错误。 */
    suspend fun rejection(): PushRejection? = when (syncDao.rejectionStatus(spaceId)) {
        SyncOpStatus.CONFLICT -> PushRejection.OP_ID_CONFLICT
        SyncOpStatus.REJECTED -> PushRejection.CONTENT_REJECTED
        else -> null
    }

    suspend fun markRejected(opId: String, reason: PushRejection) {
        val status = when (reason) {
            PushRejection.CONTENT_REJECTED -> SyncOpStatus.REJECTED
            PushRejection.OP_ID_CONFLICT -> SyncOpStatus.CONFLICT
        }
        syncDao.markRejected(spaceId, opId, status)
    }

    /** 仅在队首被拒绝时检查后续冻结快照。 */
    suspend fun claimHead(): SyncOperationEntity? = database.withWriteTransaction {
        val head = syncDao.head(spaceId) ?: return@withWriteTransaction null
        val op = if (SyncOpStatus.isolated(head.status)) {
            nextAfterRejection(listOperations()) ?: return@withWriteTransaction null
        } else head
        val ready = removeDeletedReferences(op)
        check(markInFlight(ready.opId))
        ready
    }

    /** 被拒标签可能从未到达云端。首次派发前剔除已删除引用，并持久化以保证重试载荷一致。 */
    private suspend fun removeDeletedReferences(op: SyncOperationEntity): SyncOperationEntity {
        if (op.attempts != 0 || op.entityType != SyncEntityType.NOTE || op.action != SyncAction.UPSERT) return op
        val note = SyncPayloadCodec.decodeNote(checkNotNull(op.payloadJson))
        val ids = note.tagIds.filterNot { isTombstoned(SyncEntityType.TAG, it) }
        if (ids.size == note.tagIds.size) return op
        val payload =
            SyncPayloadCodec.encodeNote(note.body, note.createdAtMs, note.updatedAtMs, ids)
        check(syncDao.updateUnsentNote(spaceId, op.opId, payload) == 1)
        return op.copy(payloadJson = payload)
    }

    /** 远端删除优先，丢弃未完成的本地更新并落地不可逆删除标记。 */
    suspend fun acceptRemoteDeletion(opId: String, serverSeq: Long) =
        database.withWriteTransaction {
            val op = syncDao.findOperation(spaceId, opId) ?: return@withWriteTransaction
            check(op.action == SyncAction.UPSERT)
            deleteRemote(op.entityType, op.entityId, serverSeq)
        }

    /** 上传拒收与拉取删除共用同一终态，保留本地已经登记的删除请求。 */
    private suspend fun deleteRemote(type: String, id: String, serverSeq: Long) {
        syncDao.purgeUpserts(spaceId, type, id)
        syncDao.upsertTombstone(SyncTombstoneEntity(spaceId, type, id, now(), serverSeq))
        if (type == SyncEntityType.NOTE) {
            dao.deleteNote(spaceId, id)
        } else {
            dao.removeTag(spaceId, id)
        }
    }

    fun observeFailedCount(): Flow<Int> = syncDao.observeFailedCount(spaceId).distinctUntilChanged()

    suspend fun listOperations(): List<SyncOperationEntity> = syncDao.listOperations(spaceId)

    suspend fun listPendingOperations(): List<SyncOperationEntity> =
        syncDao.listPendingOperations(spaceId)

    suspend fun operationsForEntity(
        entityType: String,
        entityId: String
    ): List<SyncOperationEntity> =
        syncDao.operationsForEntity(spaceId, entityType, entityId)

    /** 进程重启或同步协调器恢复时调用：把中断的 IN_FLIGHT 复位为 PENDING，沿用原 opId 重试。 */
    suspend fun recoverInterruptedOperations(): Int = syncDao.recoverInFlight(spaceId)

    suspend fun markInFlight(opId: String): Boolean = syncDao.markInFlight(spaceId, opId) == 1

    suspend fun markFailed(opId: String): Boolean = syncDao.markFailed(spaceId, opId) == 1

    /**
     * 确认指定操作已被服务端接收：仅删除精确匹配的 [opId]，绝不误删同对象更新的后续修改。
     * 若确认为删除操作，按该记录自身绑定的对象同步回写删除标记的 [serverSeq]。
     */
    suspend fun acknowledgeOperation(
        opId: String,
        serverSeq: Long? = null,
    ): Boolean = database.withWriteTransaction {
        val op = syncDao.findOperation(spaceId, opId) ?: return@withWriteTransaction false
        check(syncDao.deleteOperation(spaceId, opId) == 1)
        syncDao.clearRejected(spaceId, op.entityType, op.entityId, op.queueSeq)
        if (op.action == SyncAction.DELETE && serverSeq != null) {
            syncDao.updateTombstoneServerSeq(spaceId, op.entityType, op.entityId, serverSeq)
        }
        true
    }

    suspend fun isTombstoned(entityType: String, entityId: String): Boolean =
        syncDao.isTombstoned(spaceId, entityType, entityId)

    suspend fun findTombstone(entityType: String, entityId: String): SyncTombstoneEntity? =
        syncDao.findTombstone(spaceId, entityType, entityId)

    suspend fun loadCursor(): SyncCursorEntity? = syncDao.loadCursor(spaceId)

    /**
     * 只接收对应请求的响应。重置只清游标，保留本地数据和删除记录。
     * @return 是否立即继续拉取。末页成功、旧页失效或需先上传本地修改时均返回 false。
     */
    suspend fun receivePage(expected: SyncCursorEntity?, page: PullPage): Boolean {
        if (page.reset) {
            require(expected != null && page.changes.isEmpty() && page.tags.isEmpty())
            return database.withWriteTransaction {
                if (loadCursor() != expected) return@withWriteTransaction false
                syncDao.clearCursor(spaceId)
                true
            }
        }
        page.validateAfter(expected?.pullKey())
        val last = page.changes.lastOrNull() ?: return false
        val writer = RemotePageWriter(dao, syncDao, spaceId)
        val next = SyncCursorEntity(spaceId, last.serverSeq, last.entityType, last.entityId, now())
        val applied = applyPullPage(
            next,
            canApply = { loadCursor() == expected && writer.canApply(page) }
        ) { _, _, _ ->
            writer.apply(page) { deleteRemote(it.entityType, it.entityId, it.serverSeq) }
        }
        return applied && page.hasMore
    }

    /**
     * 在同一写事务中应用整页远端拉取变更并推进游标，远端写入不再入队。
     * 在事务内复核 [canApply]，返回 false 表示本页已过期或存在未上传的本地修改。
     * 回调抛错时，业务表变更与游标推进一并回滚。
     */
    suspend fun applyPullPage(
        nextCursor: SyncCursorEntity,
        canApply: suspend () -> Boolean = { true },
        applyRemoteChanges: suspend (NoteDao, SyncDao, String) -> Unit,
    ): Boolean {
        require(nextCursor.spaceId == spaceId)
        return database.withWriteTransaction {
            if (!canApply()) return@withWriteTransaction false
            applyRemoteChanges(dao, syncDao, spaceId)
            syncDao.upsertCursor(nextCursor)
            true
        }
    }
}

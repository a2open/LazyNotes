package com.lazynotes.shared.notes

import androidx.room3.withWriteTransaction
import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.account.SessionScope
import kotlin.uuid.Uuid

/** 本机序号用于识别预览后删除又以相同 ID 重建的笔记。 */
internal data class GuestSource(val id: String, val revision: Long, val sequence: Long)

/** 仅供当前会话确认。拒绝时丢弃预览即可，不写库、不占用源记录。 */
internal class GuestMergePreview(
    val scope: SessionScope,
    val email: String,
    val sources: List<GuestSource>,
) {
    val count: Int get() = sources.size
    val batchId: String = Uuid.random().toString()
}

internal enum class GuestMergeResult { Accepted, ReviewRequired, SessionChanged }

/** 只在明确确认后迁入。重启后由原账号的持久化队列续传，无需再次复制。 */
internal class GuestMergeCoordinator(
    private val database: NotesDatabase,
    private val session: AccountSession,
) {
    private val syncDao = database.syncDao()

    /** 无有效账号、邮箱或可迁入笔记时不展示确认入口。 */
    suspend fun preview(): GuestMergePreview? {
        val account = session.state.value?.takeIf { it.access == AccountAccess.Active } ?: return null
        val email = account.email?.takeIf { it.isNotBlank() } ?: return null
        val sources = syncDao.availableGuestSources()
        if (sources.isEmpty()) return null
        return GuestMergePreview(account.scope, email, sources).takeIf { it.isCurrent() }
    }

    /** 仅复用同一预览已提交的批次。源变化时交由调用方重新展示数量并征求同意。 */
    suspend fun confirm(preview: GuestMergePreview): GuestMergeResult = try {
        database.withWriteTransaction {
            if (!preview.isCurrent()) return@withWriteTransaction GuestMergeResult.SessionChanged
            val space = NoteSpace.Account(preview.scope.userId)
            val sync = RoomSyncRepository(database, space)
            if (sync.mergeItems(preview.batchId).isNotEmpty()) return@withWriteTransaction GuestMergeResult.Accepted
            if (syncDao.availableGuestSources() != preview.sources) {
                return@withWriteTransaction GuestMergeResult.ReviewRequired
            }
            val items = preview.sources.map {
                MergeItemEntity(preview.batchId, it.id, Uuid.random().toString(), it.revision)
            }
            sync.createMergeBatch(preview.batchId, items)
            copyNotes(space, items)
            // 批量写入期间可能已退出或切号，抛出异常让整个事务回滚。
            if (!preview.isCurrent()) throw SessionChanged()
            GuestMergeResult.Accepted
        }
    } catch (_: SessionChanged) {
        GuestMergeResult.SessionChanged
    }

    private fun GuestMergePreview.isCurrent(): Boolean {
        val account = session.state.value ?: return false
        return account.scope === scope && account.access == AccountAccess.Active && account.email == email
    }

    private suspend fun copyNotes(space: NoteSpace.Account, items: List<MergeItemEntity>) {
        val dao = database.noteDao()
        val target = RoomNoteRepository(database, space)
        // 限制每次读取的正文和 SQL 参数数量，保持同毫秒笔记和标签的原有顺序。
        for (chunk in items.chunked(500)) {
            val ids = chunk.map { it.sourceNoteId }
            val tags = dao.tagsForNotes(GUEST_SPACE_ID, ids).groupBy({ it.noteId }, { it.tagName })
            val notes = dao.notesByIds(GUEST_SPACE_ID, ids).associateBy { it.id }
            for (item in chunk) {
                val source = notes.getValue(item.sourceNoteId)
                target.insertSnapshot(
                    NoteEntity(space.spaceId, item.targetNoteId, source.body, source.createdAtMs, source.updatedAtMs),
                    tags[source.id].orEmpty(),
                )
            }
        }
    }

    private class SessionChanged : Exception()
}

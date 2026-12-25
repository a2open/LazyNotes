package com.lazynotes.shared.notes

import androidx.room3.withWriteTransaction
import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.account.SessionScope
import kotlin.uuid.Uuid

/** 本机序号用于识别预览后删除又以相同 ID 重建的笔记。 */
internal data class GuestSource(val id: String, val revision: Long, val sequence: Long)

/** 仅供当前会话确认。拒绝时丢弃预览即可，不写库、不清空游客记录。 */
internal class GuestMergePreview(
    val scope: SessionScope,
    val email: String,
    val sources: List<GuestSource>,
) {
    val count: Int get() = sources.size
}

internal enum class GuestMergeResult { Accepted, ReviewRequired, SessionChanged }

/**
 * 游客笔记确认合并协调器。
 * 用户确认后在单个 SQLite 写事务内迁入账号空间（同步登记待发操作）并清空游客源；
 * 断网或重启后由账号自身的持久化同步队列自动续传。
 */
internal class GuestMergeCoordinator(
    private val database: NotesDatabase,
    private val session: AccountSession,
) {
    private val dao = database.noteDao()

    /** 无有效账号、邮箱或可迁入笔记时不展示确认入口。 */
    suspend fun preview(): GuestMergePreview? {
        val account = session.state.value?.takeIf { it.access == AccountAccess.Active } ?: return null
        val email = account.email?.takeIf { it.isNotBlank() } ?: return null
        val sources = dao.guestSources()
        if (sources.isEmpty()) return null
        return GuestMergePreview(account.scope, email, sources).takeIf { it.isCurrent() }
    }

    /** 在单事务内复核会话与游客源快照，迁入账号空间并清空游客空间。 */
    suspend fun confirm(preview: GuestMergePreview): GuestMergeResult = try {
        database.withWriteTransaction {
            if (!preview.isCurrent()) return@withWriteTransaction GuestMergeResult.SessionChanged
            if (dao.guestSources() != preview.sources) {
                return@withWriteTransaction GuestMergeResult.ReviewRequired
            }
            val space = NoteSpace.Account(preview.scope.userId)
            moveNotes(space, preview.sources)
            dao.clearSpaceNotes(GUEST_SPACE_ID)
            dao.clearSpaceTags(GUEST_SPACE_ID)
            // 批量写入期间可能已退出或切号，抛出异常让整笔事务（写入账号 + 清空游客）一并回滚。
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

    private suspend fun moveNotes(space: NoteSpace.Account, sources: List<GuestSource>) {
        val target = RoomNoteRepository(database, space)
        // 限制每次读取的正文和 SQL 参数数量，保持同毫秒笔记和标签的原有顺序。
        for (chunk in sources.chunked(500)) {
            val ids = chunk.map { it.id }
            val tags = dao.tagsForNotes(GUEST_SPACE_ID, ids).groupBy({ it.noteId }, { it.tagName })
            val notes = dao.notesByIds(GUEST_SPACE_ID, ids).associateBy { it.id }
            for (item in chunk) {
                val source = notes.getValue(item.id)
                target.insertSnapshot(
                    NoteEntity(space.spaceId, Uuid.random().toString(), source.body, source.createdAtMs, source.updatedAtMs),
                    tags[source.id].orEmpty(),
                )
            }
        }
    }

    private class SessionChanged : Exception()
}

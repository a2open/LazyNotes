package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import androidx.room3.withWriteTransaction
import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.account.SessionScope
import kotlin.uuid.Uuid

/** 仅供当前会话确认。拒绝时丢弃预览即可，不写库、不清空游客记录。 */
internal class GuestMergePreview(
    val scope: SessionScope,
    val email: String,
    val count: Int,
)

internal enum class GuestMergeResult { Accepted, SessionChanged, InvalidInput }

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
        val account =
            session.state.value?.takeIf { it.access == AccountAccess.Active } ?: return null
        val email = account.email?.takeIf { it.isNotBlank() } ?: return null
        val count = dao.guestNoteCount()
        if (count == 0) return null
        return GuestMergePreview(account.scope, email, count).takeIf { it.isCurrent() }
    }

    /** 在单事务内复核会话，将当前全部游客笔记迁入账号空间并清空游客空间。 */
    suspend fun confirm(preview: GuestMergePreview): GuestMergeResult = try {
        database.withWriteTransaction {
            if (!preview.isCurrent()) return@withWriteTransaction GuestMergeResult.SessionChanged
            val notes = dao.timeline(GUEST_SPACE_ID)
            if (notes.isNotEmpty()) {
                val space = NoteSpace.Account(preview.scope.userId)
                moveNotes(space, notes)
                dao.clearSpaceNotes(GUEST_SPACE_ID)
                dao.clearSpaceTags(GUEST_SPACE_ID)
            }
            // 批量写入期间可能已退出或切号，抛出异常让整笔事务（写入账号 + 清空游客）一并回滚。
            if (!preview.isCurrent()) throw SessionChanged()
            GuestMergeResult.Accepted
        }
    } catch (_: SessionChanged) {
        GuestMergeResult.SessionChanged
    } catch (_: InvalidNoteInput) {
        // 只在写事务回滚后返回校验结果，防止前面已迁入的笔记被部分提交。
        GuestMergeResult.InvalidInput
    }

    private fun GuestMergePreview.isCurrent(): Boolean {
        val account = session.state.value ?: return false
        return account.scope === scope && account.access == AccountAccess.Active && account.email == email
    }

    private suspend fun moveNotes(space: NoteSpace.Account, notes: List<NoteEntity>) {
        val target = RoomNoteRepository(database, space)
        // 限制每次读取的标签关联与 SQL 参数数量，保持同毫秒笔记和标签的原有顺序。
        for (chunk in notes.chunked(500)) {
            val ids = chunk.map { it.id }
            val tags = dao.tagsForNotes(GUEST_SPACE_ID, ids).groupBy({ it.noteId }, { it.tagName })
            for (source in chunk) {
                target.insertSnapshot(
                    NoteEntity(
                        space.spaceId,
                        Uuid.random().toString(),
                        source.body,
                        source.createdAtMs,
                        source.updatedAtMs
                    ),
                    tags[source.id].orEmpty(),
                )
            }
        }
    }

    private class SessionChanged : Exception()
}

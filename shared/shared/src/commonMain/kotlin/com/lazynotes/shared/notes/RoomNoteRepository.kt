package com.lazynotes.shared.notes

import androidx.room3.withWriteTransaction
import com.lazynotes.shared.tags.tagNameError
import com.lazynotes.shared.tags.tagNameKey
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 按 [space] 绑定的单库仓储实现，读取与写入均严格限定在所属空间内。
 * 账号写入与入队共用事务，避免进程中断后出现本地已保存、重启却找不到上传任务的情况。
 * 游客只写本地，确认合并后才允许把选定内容写入账号空间。
 */
internal class RoomNoteRepository(
    private val database: NotesDatabase,
    internal val space: NoteSpace = NoteSpace.Guest,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val newOpId: () -> String = { Uuid.random().toString() },
) : NoteRepository, NoteSearchRepository, TagRepository, ProfileStatsRepository {
    private val dao = database.noteDao()
    private val syncDao = database.syncDao()
    private val spaceId = space.spaceId

    override fun observeTimeline(): Flow<List<Note>> = database.observeNotes(spaceId)

    override fun observeTags(): Flow<List<TagCount>> = dao.observeTags(spaceId).distinctUntilChanged()

    override fun observeCounts(): Flow<SpaceCounts> =
        combine(dao.observeNoteCount(spaceId), dao.observeTagCount(spaceId), ::SpaceCounts).distinctUntilChanged()

    override fun search(query: NoteQuery): Flow<List<Note>> = database.observeNotes(
        spaceId = spaceId,
        query = query.copy(keyword = query.keyword.trim(), tagIds = query.tagIds.toSet()),
    )

    override suspend fun insert(note: Note, tagNames: List<String>) {
        // 入口拦截纯空白正文，避免绕过 Store 直接写库；新建时更新时间对齐创建时间。
        require(note.body.isNotBlank())
        require(note.tags.isEmpty()) { "新建笔记请通过 tagNames 传入标签名" }
        require(tagNames.all { tagNameError(it) == null })
        database.withWriteTransaction {
            insertSnapshot(NoteEntity(spaceId, note.id, note.body, note.createdAtMs, note.createdAtMs), tagNames)
        }
    }

    /** 调用方持有写事务。合并保留原始编辑时间，普通新建使用创建时间。 */
    internal suspend fun insertSnapshot(entity: NoteEntity, tagNames: List<String>) {
        require(entity.spaceId == spaceId)
        if (space.syncEnabled) {
            check(!syncDao.isTombstoned(spaceId, SyncEntityType.NOTE, entity.id)) {
                "已删除的笔记不能通过本地新增恢复"
            }
        } else {
            // 删除后重建会从修订号 1 开始，旧回执无法区分同 ID 的新笔记。
            check(!syncDao.isSourceLockedByMerge(entity.id)) { "合并确认前不能复用游客源 ID" }
        }
        dao.insert(entity)
        val attached = dao.attach(spaceId, entity.id, tagNames.map { TagChoice.New(it) })
        if (space.syncEnabled) {
            val ts = now()
            enqueueCreatedTags(attached.createdTags, ts)
            enqueueNoteUpsert(entity, attached.orderedTagIds, ts)
        }
    }

    // 只有目标不存在或已删除才返回 false。数据库异常和协程取消均交给调用方处理。
    override suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean {
        require(body.isNotBlank())
        return database.withWriteTransaction {
            // 删除已物理移除笔记，UPDATE 命中数即可判断存在性。只有新增能重建同 ID，需查删除标记。
            if (dao.edit(spaceId, id, body, updatedAtMs) != 1) return@withWriteTransaction false
            if (space.syncEnabled) {
                val updated = checkNotNull(dao.findNote(spaceId, id))
                val tagIds = dao.tagsForNotes(spaceId, listOf(id)).map { it.tagId }
                enqueueNoteUpsert(updated, tagIds, now())
            }
            true
        }
    }

    override suspend fun delete(id: String): Boolean = database.withWriteTransaction {
        val previousTagIds = dao.tagIdsForNote(spaceId, id)
        if (dao.deleteNote(spaceId, id) == 0) return@withWriteTransaction false
        val ts = if (space.syncEnabled) now() else null
        if (ts != null) recordTombstoneAndDelete(SyncEntityType.NOTE, id, ts)
        cleanUnusedTags(previousTagIds, ts)
        true
    }

    override suspend fun noteTags(id: String): List<Tag>? = dao.noteTags(spaceId, id)

    override suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult {
        require(choices.all { it !is TagChoice.New || tagNameError(it.name) == null })
        return database.withWriteTransaction {
            if (!dao.hasNote(spaceId, noteId)) return@withWriteTransaction TagResult.MissingNote
            // 必须在解绑前校验所有旧 ID，业务失败返回时不会写入任何变更。
            for (choice in choices) {
                if (choice is TagChoice.Existing && dao.countNotes(spaceId, choice.id) == 0) {
                    return@withWriteTransaction TagResult.MissingTag
                }
            }
            val previousTagIds = dao.tagIdsForNote(spaceId, noteId)
            dao.unlink(spaceId, noteId)
            val attached = dao.attach(spaceId, noteId, choices)
            // 合并时按源修订号判断游客笔记是否仍可清理，换标签也必须让冻结的旧版本失效。
            dao.bumpNoteRevision(spaceId, noteId)
            val ts = if (space.syncEnabled) now() else null
            if (ts != null) enqueueCreatedTags(attached.createdTags, ts)
            cleanUnusedTags(previousTagIds - attached.orderedTagIds.toSet(), ts)
            if (ts != null) {
                val updated = checkNotNull(dao.findNote(spaceId, noteId))
                enqueueNoteUpsert(updated, attached.orderedTagIds, ts)
            }
            TagResult.Saved
        }
    }

    override suspend fun renameTag(id: String, name: String): TagResult {
        require(tagNameError(name) == null)
        val trimmed = name.trim()
        return database.withWriteTransaction {
            if (dao.countNotes(spaceId, id) == 0) return@withWriteTransaction TagResult.MissingTag
            val key = tagNameKey(trimmed)
            val owner = dao.findTag(spaceId, key)
            if (owner != null && owner != id) return@withWriteTransaction TagResult.NameConflict
            // 原名保存不推进修订号，仅大小写变化仍按改名处理。
            if (owner == id && dao.findTagEntity(spaceId, id)?.name == trimmed) {
                return@withWriteTransaction TagResult.Saved
            }
            if (!space.syncEnabled) dao.bumpTaggedRevisions(spaceId, id)
            dao.updateTag(spaceId, id, trimmed, key)
            if (space.syncEnabled) {
                val updated = checkNotNull(dao.findTagEntity(spaceId, id))
                enqueueTagUpsert(updated, now())
            }
            TagResult.Saved
        }
    }

    override suspend fun deleteTag(id: String, expectedCount: Int): TagResult = database.withWriteTransaction {
        val count = dao.countNotes(spaceId, id)
        if (count == 0) return@withWriteTransaction TagResult.MissingTag
        if (count != expectedCount) return@withWriteTransaction TagResult.CountChanged(count)
        if (!space.syncEnabled) dao.bumpTaggedRevisions(spaceId, id)
        dao.removeTag(spaceId, id)
        if (space.syncEnabled) {
            recordTombstoneAndDelete(SyncEntityType.TAG, id, now())
        }
        TagResult.Saved
    }

    // 仅检查本次解绑的标签，既避免无标签笔记触发额外查询，也防止误删分页拉取中暂未关联的远端标签。
    private suspend fun cleanUnusedTags(candidateIds: Collection<String>, deletedAtMs: Long?) {
        if (candidateIds.isEmpty()) return
        val unusedIds = dao.findUnusedTagIds(spaceId, candidateIds.toList())
        if (unusedIds.isEmpty()) return
        if (deletedAtMs != null) {
            for (id in unusedIds) {
                recordTombstoneAndDelete(SyncEntityType.TAG, id, deletedAtMs)
            }
        }
        dao.removeTags(spaceId, unusedIds)
    }

    // 笔记载荷引用标签 ID，先登记新标签，保证按队列顺序发送时引用已有目标。
    private suspend fun enqueueCreatedTags(createdTags: List<TagEntity>, createdAtMs: Long) {
        for (tag in createdTags) enqueueTagUpsert(tag, createdAtMs)
    }

    private suspend fun enqueueTagUpsert(tag: TagEntity, queuedAtMs: Long) {
        syncDao.enqueue(
            SyncOperationEntity(
                opId = newOpId(),
                spaceId = spaceId,
                entityType = SyncEntityType.TAG,
                entityId = tag.id,
                action = SyncAction.UPSERT,
                localRev = tag.localRev,
                payloadJson = SyncPayloadCodec.encodeTag(tag.name, tag.nameKey),
                createdAtMs = queuedAtMs,
            ),
        )
    }

    // 在写事务内冻结这一版正文和标签，重试时沿用原载荷，避免旧操作带上后续编辑。
    private suspend fun enqueueNoteUpsert(
        note: NoteEntity,
        tagIds: List<String>,
        queuedAtMs: Long,
    ) {
        syncDao.enqueue(
            SyncOperationEntity(
                opId = newOpId(),
                spaceId = spaceId,
                entityType = SyncEntityType.NOTE,
                entityId = note.id,
                action = SyncAction.UPSERT,
                localRev = note.localRev,
                payloadJson = SyncPayloadCodec.encodeNote(note.body, note.createdAtMs, note.updatedAtMs, tagIds),
                createdAtMs = queuedAtMs,
            ),
        )
    }

    private suspend fun recordTombstoneAndDelete(entityType: String, entityId: String, deletedAtMs: Long) {
        syncDao.upsertTombstone(SyncTombstoneEntity(spaceId, entityType, entityId, deletedAtMs))
        // 发送中的快照也要清除，迟到回执按旧 opId 匹配，不会移除新登记的删除操作。
        syncDao.purgeUpserts(spaceId, entityType, entityId)
        syncDao.enqueue(
            SyncOperationEntity(
                opId = newOpId(),
                spaceId = spaceId,
                entityType = entityType,
                entityId = entityId,
                action = SyncAction.DELETE,
                // 永久删除是对象的终态，使用最大修订号表示它排在所有本地编辑之后。
                localRev = Long.MAX_VALUE,
                payloadJson = null,
                createdAtMs = deletedAtMs,
            ),
        )
    }
}

package com.lazynotes.shared.notes

import androidx.room3.withWriteTransaction
import com.lazynotes.shared.sync.SyncAction
import com.lazynotes.shared.sync.SyncEntityType
import com.lazynotes.shared.sync.SyncOperationEntity
import com.lazynotes.shared.sync.SyncPayloadCodec
import com.lazynotes.shared.sync.SyncTombstoneEntity
import com.lazynotes.shared.tags.MAX_NOTE_TAGS
import com.lazynotes.shared.tags.isValidNoteBody
import com.lazynotes.shared.tags.isValidTagName
import com.lazynotes.shared.tags.tagNameError
import com.lazynotes.shared.tags.tagNameKey
import com.lazynotes.shared.tags.trimTagName
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

/** 新建或合并时内容不合规，让写事务回滚并通知调用方先修正输入。 */
internal class InvalidNoteInput : IllegalArgumentException()

/**
 * 按 [space] 绑定的单库仓储实现，读取与写入均严格限定在所属空间内。
 * 账号写入与入队共用事务，避免进程中断后出现本地已保存、重启却找不到上传任务的情况。
 * 游客只写本地，确认合并后才允许把选定内容写入账号空间。
 */
internal class RoomNoteRepository(
    private val database: NotesDatabase,
    private val space: NoteSpace = NoteSpace.Guest,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val newOpId: () -> String = { Uuid.random().toString() },
) : NoteRepository, NoteSearchRepository, TagRepository, ProfileStatsRepository {
    private val dao = database.noteDao()
    private val syncDao = database.syncDao()
    private val spaceId = space.spaceId

    override fun observeFailedNotes(): Flow<Set<String>> =
        if (space.syncEnabled) syncDao.observeFailedNotes(spaceId)
            .map { it.toSet() }
            .distinctUntilChanged()
        else super.observeFailedNotes()

    override fun observeTimeline(): Flow<List<Note>> = database.observeNotes(spaceId)

    override fun observeTags(): Flow<List<TagCount>> =
        dao.observeTags(spaceId).distinctUntilChanged()

    override fun observeCounts(): Flow<SpaceCounts> =
        combine(
            dao.observeNoteCount(spaceId),
            dao.observeTagCount(spaceId),
            ::SpaceCounts
        ).distinctUntilChanged()

    override fun search(query: NoteQuery): Flow<List<Note>> = database.observeNotes(
        spaceId = spaceId,
        query = query.copy(keyword = query.keyword.trim(), tagIds = query.tagIds.toSet()),
    )

    override suspend fun insert(note: Note, tagNames: List<String>) {
        require(note.tags.isEmpty()) { "新建笔记请通过 tagNames 传入标签名" }
        database.withWriteTransaction {
            insertSnapshot(
                NoteEntity(
                    spaceId,
                    note.id,
                    note.body,
                    note.createdAtMs,
                    note.createdAtMs
                ),
                tagNames
            )
        }
    }

    /** 调用方持有写事务。合并保留原始编辑时间，普通新建使用创建时间。 */
    internal suspend fun insertSnapshot(entity: NoteEntity, tagNames: List<String>) {
        require(entity.spaceId == spaceId)
        // 游客合并也经过这里，任一条不合规都要回滚整次迁入和已登记的操作。
        if (!entity.body.isValidNoteBody() || tagNames.any { !it.isValidTagName() }) {
            throw InvalidNoteInput()
        }
        if (space.syncEnabled) {
            check(!syncDao.isTombstoned(spaceId, SyncEntityType.NOTE, entity.id)) {
                "已删除的笔记不能通过本地新增恢复"
            }
        }
        dao.insert(entity)
        val attached = dao.attach(spaceId, entity.id, tagNames.map { TagChoice.New(it) })
        if (attached.orderedTagIds.size > MAX_NOTE_TAGS) throw InvalidNoteInput()
        if (space.syncEnabled) {
            val ts = now()
            enqueueCreatedTags(attached.createdTags, ts)
            enqueueNoteUpsert(entity, attached.orderedTagIds, ts)
        }
    }

    // 只有目标不存在或已删除才返回 false。数据库异常和协程取消均交给调用方处理。
    override suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean {
        require(body.isValidNoteBody())
        return database.withWriteTransaction {
            // 删除已物理移除笔记，UPDATE 命中数即可判断存在性。只有新增能重建同 ID，需查删除标记。
            if (dao.edit(spaceId, id, body, updatedAtMs) != 1) return@withWriteTransaction false
            if (space.syncEnabled) {
                val updated = checkNotNull(dao.findNote(spaceId, id))
                val tagIds = dao.tagIdsForNote(spaceId, id)
                require(tagIds.size <= MAX_NOTE_TAGS)
                enqueueNoteUpsert(updated, tagIds, now())
            }
            true
        }
    }

    override suspend fun delete(id: String): Boolean = database.withWriteTransaction {
        val guestTags = if (space.syncEnabled) emptyList() else dao.tagIdsForNote(spaceId, id)
        if (dao.deleteNote(spaceId, id) == 0) return@withWriteTransaction false
        if (space.syncEnabled) recordTombstoneAndDelete(SyncEntityType.NOTE, id, now())
        else cleanGuestTags(guestTags)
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
            val previous = dao.tagsForNotes(spaceId, listOf(noteId))
            dao.unlink(spaceId, noteId)
            val attached = dao.attach(spaceId, noteId, choices, previous)
            // 旧 ID 和新名称可能指向同一标签，以实际关联的去重结果为准。
            require(attached.orderedTagIds.size <= MAX_NOTE_TAGS)
            // 更换标签后递增本地修订号，但不改变正文编辑时间。
            dao.bumpNoteRevision(spaceId, noteId)
            if (space.syncEnabled) {
                val ts = now()
                enqueueCreatedTags(attached.createdTags, ts)
                val updated = checkNotNull(dao.findNote(spaceId, noteId))
                require(updated.body.isValidNoteBody())
                enqueueNoteUpsert(updated, attached.orderedTagIds, ts)
            } else {
                cleanGuestTags(previous.map { it.sourceId })
            }
            TagResult.Saved
        }
    }

    override suspend fun renameTag(id: String, name: String): TagResult {
        require(tagNameError(name) == null)
        val trimmed = name.trimTagName()
        return database.withWriteTransaction {
            if (dao.countNotes(spaceId, id) == 0) return@withWriteTransaction TagResult.MissingTag
            val current = checkNotNull(dao.findTagEntity(spaceId, id))
            // 原名保存不推进修订号，仅大小写变化仍按改名处理。
            if (current.name == trimmed) return@withWriteTransaction TagResult.Saved
            val key = tagNameKey(trimmed)
            if (key != current.nameKey) {
                val owner = dao.findTag(spaceId, key)
                if (owner != null && dao.countNotes(
                        spaceId,
                        owner
                    ) > 0
                ) return@withWriteTransaction TagResult.NameConflict
            }
            // 先取出整组再改名，避免前一条写入改变后续查找范围。
            for (tag in dao.tagsByKey(spaceId, current.nameKey)) {
                dao.updateTag(spaceId, tag.id, trimmed, key)
                if (space.syncEnabled) enqueueTagUpsert(
                    checkNotNull(
                        dao.findTagEntity(
                            spaceId,
                            tag.id
                        )
                    ),
                    now()
                )
            }
            TagResult.Saved
        }
    }

    override suspend fun deleteTag(id: String, expectedCount: Int): TagResult =
        database.withWriteTransaction {
            val count = dao.countNotes(spaceId, id)
            if (count == 0) return@withWriteTransaction TagResult.MissingTag
            if (count != expectedCount) return@withWriteTransaction TagResult.CountChanged(count)
            val key = checkNotNull(dao.findTagEntity(spaceId, id)).nameKey
            for (tag in dao.tagsByKey(spaceId, key)) {
                dao.removeTag(spaceId, tag.id)
                if (space.syncEnabled) recordTombstoneAndDelete(SyncEntityType.TAG, tag.id, now())
            }
            TagResult.Saved
        }

    // 只有游客库能确定全部引用。账号空间可能还有未拉取的笔记，零引用时隐藏标签，显式删除才上传墓碑。
    private suspend fun cleanGuestTags(candidateIds: List<String>) {
        if (candidateIds.isEmpty()) return
        val unusedIds = dao.findUnusedTagIds(spaceId, candidateIds)
        if (unusedIds.isNotEmpty()) dao.removeTags(spaceId, unusedIds)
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
                payloadJson = SyncPayloadCodec.encodeNote(
                    note.body,
                    note.createdAtMs,
                    note.updatedAtMs,
                    tagIds
                ),
                createdAtMs = queuedAtMs,
            ),
        )
    }

    private suspend fun recordTombstoneAndDelete(
        entityType: String,
        entityId: String,
        deletedAtMs: Long
    ) {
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

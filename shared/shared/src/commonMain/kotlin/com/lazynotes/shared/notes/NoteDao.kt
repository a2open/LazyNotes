package com.lazynotes.shared.notes

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Transaction
import com.lazynotes.shared.tags.tagNameKey
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

/** 笔记表实体：`(space_id, id)` 建唯一索引按空间防重，`(space_id, created_at_ms, local_seq)` 对齐时间线排序。 */
@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["space_id", "id"], unique = true),
        Index(value = ["space_id", "created_at_ms", "local_seq"]),
    ],
)
internal data class NoteEntity(
    @ColumnInfo(name = "space_id") val spaceId: String,
    val id: String,
    val body: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    /** 本地修订号：新建为 1，每次正文或标签关联修改单调递增，用于同步队列与回执核对。 */
    @ColumnInfo(name = "local_rev") val localRev: Long = 1L,
    // 同毫秒按本机写入顺序排列。业务层始终用 (spaceId, UUID) 定位笔记。
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "local_seq") val localSeq: Long = 0,
)

/** 标签写入结果，供外层写事务把新建标签与最终关联同步登记进待发队列。 */
internal data class AttachedTags(
    val createdTags: List<TagEntity>,
    val orderedTagIds: List<String>,
)

/**
 * [RoomNoteRepository] 的多空间数据库操作，全部读写均强制限定 `space_id`。
 */
@Dao
internal abstract class NoteDao {
    /** 游客标签改名或删除会改变合并快照，在解除关联前更新源修订号。 */
    @Query(
        "UPDATE notes SET local_rev = local_rev + 1 WHERE space_id = :spaceId AND id IN " +
            "(SELECT note_id FROM note_tags WHERE space_id = :spaceId AND tag_id = :tagId)",
    )
    abstract suspend fun bumpTaggedRevisions(spaceId: String, tagId: String)

    /** 首页按创建时间从早到晚展示当前空间笔记，同毫秒按本机序号排列。 */
    @Query("SELECT * FROM notes WHERE space_id = :spaceId ORDER BY created_at_ms, local_seq")
    abstract suspend fun timeline(spaceId: String): List<NoteEntity>

    /** 合并时只读取本批次已授权的笔记。 */
    @Query("SELECT * FROM notes WHERE space_id = :spaceId AND id IN (:ids)")
    abstract suspend fun notesByIds(spaceId: String, ids: List<String>): List<NoteEntity>

    /** 按空间检索笔记，详见 [SEARCH_ROWS]。 */
    @Query(SEARCH_ROWS)
    abstract suspend fun search(
        spaceId: String,
        keyword: String,
        fromMs: Long,
        untilMs: Long?,
        untagged: Boolean,
        ids: List<String>,
        required: Int,
    ): List<NoteEntity>

    /** 读取当前空间全部关联，供时间线与无条件搜索一次装配。 */
    @Query(TAG_ROWS + " WHERE nt.space_id = :spaceId ORDER BY nt.note_id, nt.position")
    abstract suspend fun allNoteTags(spaceId: String): List<NoteTagRow>

    /** 对当前空间内一批命中笔记按保存顺序取回全部标签。 */
    @Query(TAG_ROWS + " WHERE nt.space_id = :spaceId AND nt.note_id IN (:noteIds) ORDER BY nt.note_id, nt.position")
    abstract suspend fun tagsForNotes(spaceId: String, noteIds: List<String>): List<NoteTagRow>

    /** 读取指定空间内的单条笔记实体，用于写事务内获取最新 `local_rev` 与时间戳。 */
    @Query("SELECT * FROM notes WHERE space_id = :spaceId AND id = :id")
    abstract suspend fun findNote(spaceId: String, id: String): NoteEntity?

    /** 读取指定空间内的单个标签实体，用于改名同步入队。 */
    @Query("SELECT * FROM tags WHERE space_id = :spaceId AND id = :id")
    abstract suspend fun findTagEntity(spaceId: String, id: String): TagEntity?

    /** 按笔记 ID 读取当前空间已保存的有序标签；目标不存在返回 null，未分类返回空列表。 */
    @Transaction
    open suspend fun noteTags(spaceId: String, id: String): List<Tag>? {
        if (!hasNote(spaceId, id)) return null
        return tagsForNotes(spaceId, listOf(id)).displayTags()
    }

    /** 管理页只展示当前空间仍被使用的标签。 */
    @Query(
        "SELECT display.id, display.name, COUNT(DISTINCT nt.note_id) AS count " + TAG_LINKS +
            "WHERE nt.space_id = :spaceId GROUP BY display.id ORDER BY display.name_key",
    )
    abstract fun observeTags(spaceId: String): Flow<List<TagCount>>

    /** 统计当前空间的已保存笔记数，供个人主页实时订阅。 */
    @Query("SELECT COUNT(*) FROM notes WHERE space_id = :spaceId")
    abstract fun observeNoteCount(spaceId: String): Flow<Int>

    /** 统计当前空间仍有关联的标签数，与标签管理页展示口径一致。 */
    @Query(
        "SELECT COUNT(DISTINCT t.name_key) FROM note_tags nt JOIN tags t " +
            "ON t.space_id = nt.space_id AND t.id = nt.tag_id WHERE nt.space_id = :spaceId",
    )
    abstract fun observeTagCount(spaceId: String): Flow<Int>

    /** 新增笔记；使用默认 ABORT 策略，同空间重复 `id` 会抛出异常。 */
    @Insert
    abstract suspend fun insert(note: NoteEntity)

    /** 编辑更新正文、更新时间并递增本地修订号，保留原标签和时间线位置。 */
    @Query(
        "UPDATE notes SET body = :body, updated_at_ms = :updatedAtMs, local_rev = local_rev + 1 " +
            "WHERE space_id = :spaceId AND id = :id",
    )
    abstract suspend fun edit(spaceId: String, id: String, body: String, updatedAtMs: Long): Int

    /** 替换标签后仅递增本地修订号，不改变正文编辑时间 `updated_at_ms`。 */
    @Query("UPDATE notes SET local_rev = local_rev + 1 WHERE space_id = :spaceId AND id = :id")
    abstract suspend fun bumpNoteRevision(spaceId: String, id: String): Int

    /** 远端拉取覆盖已有笔记：保留本机 `local_seq`，不重新入队。 */
    @Query(
        "UPDATE notes SET body = :body, updated_at_ms = :updatedAtMs " +
            "WHERE space_id = :spaceId AND id = :id",
    )
    abstract suspend fun applyRemoteNoteUpdate(spaceId: String, id: String, body: String, updatedAtMs: Long): Int

    /** 远端拉取覆盖已有标签名称与比较键，不递增本机修订号、不重新入队。 */
    @Query("UPDATE tags SET name = :name, name_key = :key WHERE space_id = :spaceId AND id = :id")
    abstract suspend fun applyRemoteTagUpdate(spaceId: String, id: String, name: String, key: String): Int

    /** 外键级联删除该空间内目标笔记的关联。 */
    @Query("DELETE FROM notes WHERE space_id = :spaceId AND id = :id")
    abstract suspend fun deleteNote(spaceId: String, id: String): Int

    /** 检查当前空间内笔记是否存在。 */
    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE space_id = :spaceId AND id = :id)")
    abstract suspend fun hasNote(spaceId: String, id: String): Boolean

    /** 按 [tagNameKey] 在当前空间内查找标签 ID。 */
    @Query("SELECT MIN(id) FROM tags WHERE space_id = :spaceId AND name_key = :key")
    abstract suspend fun findTag(spaceId: String, key: String): String?

    /** 本地管理操作面向整个同名组，远端事件仍只操作指定 ID。 */
    @Query("SELECT * FROM tags WHERE space_id = :spaceId AND name_key = :key ORDER BY id")
    abstract suspend fun tagsByKey(spaceId: String, key: String): List<TagEntity>

    /** 与标签管理页相同，按同名组统计去重后的笔记数。 */
    @Query(
        "SELECT COUNT(DISTINCT nt.note_id) FROM note_tags nt JOIN tags t " +
            "ON t.space_id = nt.space_id AND t.id = nt.tag_id " +
            "WHERE nt.space_id = :spaceId AND t.name_key = (SELECT name_key FROM tags WHERE space_id = :spaceId AND id = :id)",
    )
    abstract suspend fun countNotes(spaceId: String, id: String): Int

    /** 按保存顺序读取真实 ID，正文编辑不得把同名组的显示 ID 写回云端。 */
    @Query("SELECT tag_id FROM note_tags WHERE space_id = :spaceId AND note_id = :noteId ORDER BY position")
    abstract suspend fun tagIdsForNote(spaceId: String, noteId: String): List<String>

    /** 仅在本次解绑的候选标签中筛出已无任何关联的孤儿标签，避免误删分页拉取中尚未绑定的远端标签。 */
    @Query(
        "SELECT id FROM tags WHERE space_id = :spaceId AND id IN (:candidateIds) AND NOT EXISTS (" +
            "SELECT 1 FROM note_tags WHERE space_id = tags.space_id AND tag_id = tags.id)",
    )
    abstract suspend fun findUnusedTagIds(spaceId: String, candidateIds: List<String>): List<String>

    /** 本地新建在写事务内按名称复用，远端拉取按真实 ID 插入。 */
    @Insert
    abstract suspend fun insertTag(tag: TagEntity)

    /** 批量写入同空间笔记标签关联。 */
    @Insert
    abstract suspend fun link(rows: List<NoteTagEntity>)

    /** 解除当前空间某条笔记的全部标签关联。 */
    @Query("DELETE FROM note_tags WHERE space_id = :spaceId AND note_id = :id")
    abstract suspend fun unlink(spaceId: String, id: String)

    /** 批量移除当前空间内已确认无关联的孤儿标签。 */
    @Query("DELETE FROM tags WHERE space_id = :spaceId AND id IN (:ids)")
    abstract suspend fun removeTags(spaceId: String, ids: List<String>): Int

    /** 同步更新显示名、比较键并递增本地修订号，保持稳定 ID 不变。 */
    @Query(
        "UPDATE tags SET name = :name, name_key = :key, local_rev = local_rev + 1 " +
            "WHERE space_id = :spaceId AND id = :id",
    )
    abstract suspend fun updateTag(spaceId: String, id: String, name: String, key: String): Int

    /** 删除当前空间内指定标签，外键仅级联清除本空间关联行，保留笔记正文。 */
    @Query("DELETE FROM tags WHERE space_id = :spaceId AND id = :id")
    abstract suspend fun removeTag(spaceId: String, id: String): Int

    /** 注销账号清理：清空该空间的全部笔记（级联清除 note_tags）。 */
    @Query("DELETE FROM notes WHERE space_id = :spaceId")
    abstract suspend fun clearSpaceNotes(spaceId: String)

    /** 注销账号清理：清空该空间的全部标签。 */
    @Query("DELETE FROM tags WHERE space_id = :spaceId")
    abstract suspend fun clearSpaceTags(spaceId: String)

    /** 在调用方的写事务内绑定标签。替换时传入解绑前的关联，保留未移除标签的原始 ID。 */
    internal suspend fun attach(
        spaceId: String,
        noteId: String,
        choices: List<TagChoice>,
        previous: List<NoteTagRow> = emptyList(),
    ): AttachedTags {
        val ids = linkedSetOf<String>()
        val created = mutableListOf<TagEntity>()
        for (choice in choices) {
            ids += when (choice) {
                // 面板持有同名组的显示 ID。编辑其他标签时不能把原笔记改绑到另一台设备创建的同名标签。
                is TagChoice.Existing -> previous.firstOrNull { it.tagId == choice.id }?.sourceId ?: choice.id
                is TagChoice.New -> {
                    val key = tagNameKey(choice.name)
                    findTag(spaceId, key) ?: Uuid.random().toString().also { id ->
                        val entity = TagEntity(spaceId, id, choice.name.trim(), key)
                        insertTag(entity)
                        created += entity
                    }
                }
            }
        }
        val ordered = ids.toList()
        if (ordered.isNotEmpty()) {
            link(ordered.mapIndexed { index, id -> NoteTagEntity(spaceId, noteId, id, index) })
        }
        return AttachedTags(created, ordered)
    }
}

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

/** 笔记表实体：`id` 建唯一索引用于定位与防重，`(created_at_ms, local_seq)` 联合索引对齐时间线排序。 */
@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["created_at_ms", "local_seq"]),
    ],
)
internal data class NoteEntity(
    val id: String,
    val body: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    // 同毫秒按本机写入顺序排列。业务层始终用 UUID 定位笔记。
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "local_seq") val localSeq: Long = 0,
)

/**
 * [RoomNoteRepository] 的数据库操作。阅读写入流程时，可从下方的 `@Transaction` 方法开始。
 *
 * [observeNotes] 在同一读事务内先取笔记、再取标签，避免多标签导致长正文重复加载。
 * 写入时，受保护的单条 SQL 由事务方法组合调用。业务冲突在修改前返回，存储异常向上抛出并触发回滚。
 */
@Dao
internal abstract class NoteDao {
    /** 首页按创建时间从早到晚展示，同毫秒写入的笔记按本机序号排列。 */
    @Query("SELECT * FROM notes ORDER BY created_at_ms, local_seq")
    abstract suspend fun timeline(): List<NoteEntity>

    /**
     * 按正文、创建时间和标签取交集，结果按时间线的反向顺序返回。
     * 时间范围包含 [fromMs]，不包含 [untilMs]，上界为空时不限结束时间。
     * [required] 必须等于去重后的 [ids] 数量，确保命中全部所选标签。
     * 数量为零时跳过指定标签筛选，此时可用 [untagged] 限定为未分类笔记。
     */
    @Query(SEARCH_ROWS)
    abstract suspend fun search(
        keyword: String, fromMs: Long, untilMs: Long?, untagged: Boolean, ids: List<String>, required: Int,
    ): List<NoteEntity>

    /** 时间线和无条件搜索需要全部关联，一次读取可省去分批绑定笔记 ID 的开销。 */
    @Query(TAG_ROWS + " ORDER BY nt.note_id, nt.position")
    abstract suspend fun allNoteTags(): List<NoteTagRow>

    /** 对一批命中笔记按保存顺序取回全部标签，包括未参与筛选的标签。 */
    @Query(TAG_ROWS + " WHERE nt.note_id IN (:noteIds) ORDER BY nt.note_id, nt.position")
    abstract suspend fun tagsForNotes(noteIds: List<String>): List<NoteTagRow>

    /** 按笔记 ID 读取当前关联的有序标签；笔记不存在返回 null，未分类返回空列表。 */
    @Transaction
    open suspend fun noteTags(id: String): List<Tag>? {
        if (!hasNote(id)) return null
        return tagsForNotes(listOf(id)).map { Tag(it.tagId, it.tagName) }
    }

    /** 管理页只展示仍被使用的标签。关联表的联合主键保证同一笔记只计一次。 */
    @Query("SELECT t.id, t.name, COUNT(*) AS count FROM tags t JOIN note_tags nt ON t.id = nt.tag_id " +
        "GROUP BY t.id ORDER BY t.name_key")
    abstract fun observeTags(): Flow<List<TagCount>>

    /** 统计当前空间的已保存笔记数，供个人主页实时订阅。 */
    @Query("SELECT COUNT(*) FROM notes")
    abstract fun observeNoteCount(): Flow<Int>

    /** 统计当前空间仍有关联的标签数，与标签管理页展示口径一致。 */
    @Query("SELECT COUNT(DISTINCT tag_id) FROM note_tags")
    abstract fun observeTagCount(): Flow<Int>

    /** 新增记录；使用默认 ABORT 策略，重复 `id` 会抛出异常。 */
    @Insert
    protected abstract suspend fun insert(note: NoteEntity)

    /** 编辑只更新正文与更新时间，保留原标签和时间线位置。返回 0 表示笔记已不存在。 */
    @Query("UPDATE notes SET body = :body, updated_at_ms = :updatedAtMs WHERE id = :id")
    abstract suspend fun edit(id: String, body: String, updatedAtMs: Long): Int

    /** 外键级联删除该笔记的关联，失去最后一条关联的标签由 [cleanUnused] 清理。 */
    @Query("DELETE FROM notes WHERE id = :id")
    protected abstract suspend fun deleteNote(id: String): Int

    /** 标签面板打开期间笔记可能已删除，即使提交空集合也要检查目标。 */
    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE id = :id)")
    protected abstract suspend fun hasNote(id: String): Boolean

    /** 按 [tagNameKey] 生成的比较键查找，供新建时复用 ID 和改名时检测冲突。 */
    @Query("SELECT id FROM tags WHERE name_key = :key")
    protected abstract suspend fun findTag(key: String): String?

    /** 已提交的标签至少关联一条笔记，因此计数为零时可将旧 ID 视为失效。 */
    @Query("SELECT COUNT(*) FROM note_tags WHERE tag_id = :id")
    protected abstract suspend fun countNotes(id: String): Int

    /** 名称键的唯一索引兜底防重，插入冲突时让整个写事务回滚。 */
    @Insert
    protected abstract suspend fun insertTag(tag: TagEntity)

    /** [attach] 已按最终标签 ID 去重并分配显示位置，避免重复关联违反联合主键。 */
    @Insert
    protected abstract suspend fun link(rows: List<NoteTagEntity>)

    /** 替换时仅解除当前笔记的关联，暂时保留标签供后续重新绑定。 */
    @Query("DELETE FROM note_tags WHERE note_id = :id")
    protected abstract suspend fun unlink(id: String)

    /** 只在关联变更完成后清理，其他笔记仍在使用的标签会保留。 */
    @Query("DELETE FROM tags WHERE NOT EXISTS (SELECT 1 FROM note_tags WHERE tag_id = tags.id)")
    protected abstract suspend fun cleanUnused()

    /** 同步更新显示名和比较键，保持 ID 不变，所有引用自动沿用新名称。 */
    @Query("UPDATE tags SET name = :name, name_key = :key WHERE id = :id")
    protected abstract suspend fun updateTag(id: String, name: String, key: String)

    /** 全局删除标签时，外键只级联清除关联行，保留笔记正文。 */
    @Query("DELETE FROM tags WHERE id = :id")
    protected abstract suspend fun removeTag(id: String)

    /** 正文和已校验的标签名一次提交，关联写入失败时笔记与新建标签一并回滚。 */
    @Transaction
    open suspend fun insertTagged(note: NoteEntity, names: List<String>) {
        insert(note)
        if (names.isNotEmpty()) attach(note.id, names.map { TagChoice.New(it) })
    }

    /** 删除笔记并清理不再使用的标签。目标已不存在时返回 false，不执行清理。 */
    @Transaction
    open suspend fun delete(id: String): Boolean {
        if (deleteNote(id) == 0) return false
        cleanUnused()
        return true
    }

    /** 用面板提交的完整选择替换原关联，空列表表示未分类。失效的旧 ID 不按名称重建。 */
    @Transaction
    open suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult {
        if (!hasNote(noteId)) return TagResult.MissingNote
        // 必须在解绑前校验所有旧 ID，业务失败返回时事务不会自动回滚。
        for (choice in choices) {
            if (choice is TagChoice.Existing && countNotes(choice.id) == 0) return TagResult.MissingTag
        }
        unlink(noteId)
        // 若这条笔记是某标签的唯一引用，提前清理会误删用户仍然选中的标签。
        attach(noteId, choices)
        cleanUnused()
        return TagResult.Saved
    }

    /** 在调用方的写事务内绑定标签。笔记必须已存在且没有旧关联，已有标签 ID 须先校验。 */
    private suspend fun attach(noteId: String, choices: List<TagChoice>) {
        // 手动输入的名称可能与已选 ID 指向同一标签，解析为 ID 后再去重，保留首次出现的位置。
        val ids = linkedSetOf<String>()
        for (choice in choices) {
            ids += when (choice) {
                is TagChoice.Existing -> choice.id
                is TagChoice.New -> {
                    val key = tagNameKey(choice.name)
                    findTag(key) ?: Uuid.random().toString().also {
                        insertTag(TagEntity(it, choice.name.trim(), key))
                    }
                }
            }
        }
        if (ids.isNotEmpty()) link(ids.mapIndexed { index, id -> NoteTagEntity(noteId, id, index) })
    }

    /** 按稳定 ID 改名。允许只调整自身大小写，禁止占用其他标签的名称。 */
    @Transaction
    open suspend fun renameTag(id: String, name: String): TagResult {
        if (countNotes(id) == 0) return TagResult.MissingTag
        val key = tagNameKey(name)
        val owner = findTag(key)
        if (owner != null && owner != id) return TagResult.NameConflict
        updateTag(id, name, key)
        return TagResult.Saved
    }

    /**
     * [expectedCount] 是用户在确认框中看到的受影响笔记数。
     * 复核和删除共用写事务，防止两步之间关联再次变化。数量不符时返回最新计数供重新确认。
     */
    @Transaction
    open suspend fun deleteTag(id: String, expectedCount: Int): TagResult {
        val count = countNotes(id)
        if (count == 0) return TagResult.MissingTag
        if (count != expectedCount) return TagResult.CountChanged(count)
        removeTag(id)
        return TagResult.Saved
    }
}

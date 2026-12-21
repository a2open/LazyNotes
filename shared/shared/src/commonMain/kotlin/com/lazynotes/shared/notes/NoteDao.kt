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

/** Room DAO 契约，所有持久化读写均经由 [RoomNoteRepository] 暴露给上层。 */
@Dao
internal abstract class NoteDao {
    /** 正文只读取一次，关联由同一读事务内的批量查询补齐。 */
    @Query("SELECT * FROM notes ORDER BY created_at_ms, local_seq")
    abstract suspend fun timeline(): List<NoteEntity>

    @Query(SEARCH_ROWS)
    abstract suspend fun search(
        keyword: String, fromMs: Long, untilMs: Long?, untagged: Boolean, ids: List<String>, required: Int,
    ): List<NoteEntity>

    @Query(TAG_ROWS + " ORDER BY nt.note_id, nt.position")
    abstract suspend fun allNoteTags(): List<NoteTagRow>

    @Query(TAG_ROWS + " WHERE nt.note_id IN (:noteIds) ORDER BY nt.note_id, nt.position")
    abstract suspend fun tagsForNotes(noteIds: List<String>): List<NoteTagRow>

    @Query("SELECT t.id, t.name, COUNT(*) AS count FROM tags t JOIN note_tags nt ON t.id = nt.tag_id " +
        "GROUP BY t.id ORDER BY t.name_key")
    abstract fun observeTags(): Flow<List<TagCount>>

    /** 新增记录；使用默认 ABORT 策略，重复 `id` 会抛出异常。 */
    @Insert
    protected abstract suspend fun insert(note: NoteEntity)

    /** 按 `id` 原位更新正文与更新时间（不改创建时间），返回受影响行数（0 表示目标不存在）。 */
    @Query("UPDATE notes SET body = :body, updated_at_ms = :updatedAtMs WHERE id = :id")
    abstract suspend fun edit(id: String, body: String, updatedAtMs: Long): Int

    /** 按 `id` 物理删除记录，返回受影响行数（0 表示目标不存在）。 */
    @Query("DELETE FROM notes WHERE id = :id")
    protected abstract suspend fun deleteNote(id: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE id = :id)")
    protected abstract suspend fun hasNote(id: String): Boolean

    @Query("SELECT id FROM tags WHERE name_key = :key")
    protected abstract suspend fun findTag(key: String): String?

    @Query("SELECT COUNT(*) FROM note_tags WHERE tag_id = :id")
    protected abstract suspend fun countNotes(id: String): Int

    @Insert
    protected abstract suspend fun insertTag(tag: TagEntity)

    @Insert
    protected abstract suspend fun link(rows: List<NoteTagEntity>)

    @Query("DELETE FROM note_tags WHERE note_id = :id")
    protected abstract suspend fun unlink(id: String)

    @Query("DELETE FROM tags WHERE NOT EXISTS (SELECT 1 FROM note_tags WHERE tag_id = tags.id)")
    protected abstract suspend fun cleanUnused()

    @Query("UPDATE tags SET name = :name, name_key = :key WHERE id = :id")
    protected abstract suspend fun updateTag(id: String, name: String, key: String)

    @Query("DELETE FROM tags WHERE id = :id")
    protected abstract suspend fun removeTag(id: String)

    @Transaction
    open suspend fun insertTagged(note: NoteEntity, names: List<String>) {
        insert(note)
        if (names.isNotEmpty()) attach(note.id, names.map { TagChoice.New(it) })
    }

    @Transaction
    open suspend fun delete(id: String): Boolean {
        if (deleteNote(id) == 0) return false
        cleanUnused()
        return true
    }

    @Transaction
    open suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult {
        if (!hasNote(noteId)) return TagResult.MissingNote
        // 必须在解绑前校验所有旧 ID，业务失败返回时事务不会自动回滚。
        for (choice in choices) {
            if (choice is TagChoice.Existing && countNotes(choice.id) == 0) return TagResult.MissingTag
        }
        unlink(noteId)
        attach(noteId, choices)
        cleanUnused()
        return TagResult.Saved
    }

    private suspend fun attach(noteId: String, choices: List<TagChoice>) {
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

    @Transaction
    open suspend fun renameTag(id: String, name: String): TagResult {
        if (countNotes(id) == 0) return TagResult.MissingTag
        val key = tagNameKey(name)
        val owner = findTag(key)
        if (owner != null && owner != id) return TagResult.NameConflict
        updateTag(id, name, key)
        return TagResult.Saved
    }

    @Transaction
    open suspend fun deleteTag(id: String, expectedCount: Int): TagResult {
        val count = countNotes(id)
        if (count == 0) return TagResult.MissingTag
        if (count != expectedCount) return TagResult.CountChanged(count)
        removeTag(id)
        return TagResult.Saved
    }
}

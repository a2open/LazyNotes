package com.lazynotes.shared.notes

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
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
internal interface NoteDao {
    /** 按创建时间、本机写入序号升序持续发出完整时间线。 */
    @Query("SELECT * FROM notes ORDER BY created_at_ms ASC, local_seq ASC")
    fun observeTimeline(): Flow<List<NoteEntity>>

    /** 新增记录；使用默认 ABORT 策略，重复 `id` 会抛出异常。 */
    @Insert
    suspend fun insert(note: NoteEntity)

    /** 按 `id` 原位更新正文与更新时间（不改创建时间），返回受影响行数（0 表示目标不存在）。 */
    @Query("UPDATE notes SET body = :body, updated_at_ms = :updatedAtMs WHERE id = :id")
    suspend fun edit(id: String, body: String, updatedAtMs: Long): Int

    /** 按 `id` 物理删除记录，返回受影响行数（0 表示目标不存在）。 */
    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String): Int
}

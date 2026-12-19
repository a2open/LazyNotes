package com.lazynotes.shared.notes

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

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

@Dao
internal interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY created_at_ms ASC, local_seq ASC")
    fun observeTimeline(): Flow<List<NoteEntity>>

    @Insert
    suspend fun insert(note: NoteEntity)

    @Query("UPDATE notes SET body = :body, updated_at_ms = :updatedAtMs WHERE id = :id")
    suspend fun edit(id: String, body: String, updatedAtMs: Long): Int

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String): Int
}

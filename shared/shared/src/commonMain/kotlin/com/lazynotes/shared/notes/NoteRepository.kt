package com.lazynotes.shared.notes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal data class Note(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val updatedAtMs: Long = createdAtMs,
)

internal interface NoteRepository {
    fun observeTimeline(): Flow<List<Note>>
    suspend fun insert(note: Note)
    suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean
    suspend fun delete(id: String): Boolean
}

internal class RoomNoteRepository(private val dao: NoteDao) : NoteRepository {
    override fun observeTimeline(): Flow<List<Note>> = dao.observeTimeline().map { rows ->
        rows.map { Note(it.id, it.body, it.createdAtMs, it.updatedAtMs) }
    }

    override suspend fun insert(note: Note) {
        require(note.body.isNotBlank())
        dao.insert(NoteEntity(note.id, note.body, note.createdAtMs, note.createdAtMs))
    }

    // 只有目标不存在才返回 false。数据库异常和协程取消均交给调用方处理。
    override suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean {
        require(body.isNotBlank())
        return dao.edit(id, body, updatedAtMs) == 1
    }

    override suspend fun delete(id: String): Boolean = dao.delete(id) == 1
}

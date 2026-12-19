package com.lazynotes.shared.notes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 共享层笔记业务模型，与 Room 实体解耦；[createdAtMs] 创建后不变，编辑仅更新 [updatedAtMs]。 */
internal data class Note(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val updatedAtMs: Long = createdAtMs,
)

/** 笔记仓储契约：存储异常与协程取消均原样上抛，不静默吞错或补插。 */
internal interface NoteRepository {
    /** 订阅按创建时间升序排列的完整时间线。 */
    fun observeTimeline(): Flow<List<Note>>
    /** 新增笔记；空白正文或重复 `id` 均抛出异常。 */
    suspend fun insert(note: Note)
    /** 按 `id` 修改正文与更新时间；目标不存在返回 false。 */
    suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean
    /** 按 `id` 物理删除；目标不存在返回 false。 */
    suspend fun delete(id: String): Boolean
}

internal class RoomNoteRepository(private val dao: NoteDao) : NoteRepository {
    override fun observeTimeline(): Flow<List<Note>> = dao.observeTimeline().map { rows ->
        rows.map { Note(it.id, it.body, it.createdAtMs, it.updatedAtMs) }
    }

    override suspend fun insert(note: Note) {
        // 入口拦截纯空白正文，避免绕过 Store 直接写库；新建时更新时间对齐创建时间。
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

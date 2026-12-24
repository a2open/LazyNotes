package com.lazynotes.shared.notes

import com.lazynotes.shared.tags.tagNameError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** 仓储接口共享同一数据库，读取和写入均由 Room 在后台执行。 */
internal class RoomNoteRepository(private val database: NotesDatabase) :
    NoteRepository, NoteSearchRepository, TagRepository, ProfileStatsRepository {
    private val dao = database.noteDao()

    override fun observeTimeline() = database.observeNotes()

    override fun observeTags() = dao.observeTags()

    override fun observeCounts(): Flow<SpaceCounts> =
        combine(dao.observeNoteCount(), dao.observeTagCount(), ::SpaceCounts)

    override fun search(query: NoteQuery): Flow<List<Note>> {
        return database.observeNotes(query.copy(keyword = query.keyword.trim(), tagIds = query.tagIds.toSet()))
    }

    override suspend fun insert(note: Note, tagNames: List<String>) {
        // 入口拦截纯空白正文，避免绕过 Store 直接写库；新建时更新时间对齐创建时间。
        require(note.body.isNotBlank())
        require(note.tags.isEmpty()) { "新建笔记请通过 tagNames 传入标签名" }
        require(tagNames.all { tagNameError(it) == null })
        dao.insertTagged(NoteEntity(note.id, note.body, note.createdAtMs, note.createdAtMs), tagNames)
    }

    // 只有目标不存在才返回 false。数据库异常和协程取消均交给调用方处理。
    override suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean {
        require(body.isNotBlank())
        return dao.edit(id, body, updatedAtMs) == 1
    }

    override suspend fun delete(id: String) = dao.delete(id)

    override suspend fun noteTags(id: String): List<Tag>? = dao.noteTags(id)

    override suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult {
        require(choices.all { it !is TagChoice.New || tagNameError(it.name) == null })
        return dao.replaceTags(noteId, choices)
    }

    override suspend fun renameTag(id: String, name: String): TagResult {
        require(tagNameError(name) == null)
        return dao.renameTag(id, name.trim())
    }

    override suspend fun deleteTag(id: String, expectedCount: Int) = dao.deleteTag(id, expectedCount)
}

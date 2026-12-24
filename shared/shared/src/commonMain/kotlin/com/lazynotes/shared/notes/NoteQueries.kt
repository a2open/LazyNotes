package com.lazynotes.shared.notes

import androidx.room3.withReadTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** 关联查询仅携带归属和标签，长正文不会随标签数量重复分配。 */
internal data class NoteTagRow(val noteId: String, val tagId: String, val tagName: String)

internal const val TAG_ROWS = """
    SELECT nt.note_id AS noteId, t.id AS tagId, t.name AS tagName
    FROM note_tags nt JOIN tags t ON t.space_id = nt.space_id AND t.id = nt.tag_id
"""

// 按空间限定笔记及标签关联，筛选笔记后仍需加载命中笔记在同空间的全部标签。
internal const val SEARCH_ROWS = """
    SELECT n.* FROM notes n
    WHERE n.space_id = :spaceId
      AND n.created_at_ms >= :fromMs AND (:untilMs IS NULL OR n.created_at_ms < :untilMs)
      AND (:keyword = '' OR instr(lower(n.body), lower(:keyword)) > 0)
      AND (:untagged = 0 OR NOT EXISTS (
          SELECT 1 FROM note_tags WHERE space_id = n.space_id AND note_id = n.id
      ))
      AND (:required = 0 OR n.id IN (
          SELECT note_id FROM note_tags WHERE space_id = :spaceId AND tag_id IN (:ids)
          GROUP BY note_id HAVING COUNT(*) = :required
      ))
    ORDER BY n.created_at_ms DESC, n.local_seq DESC
"""

// 每个笔记 ID 占一个绑定参数，分批限制 SQL 长度及临时关联列表大小。
private const val TAG_BATCH_SIZE = 900

/** 三张表任一变化都要刷新当前空间，包括只改标签名、只替换关联的情况。 */
internal fun NotesDatabase.observeNotes(
    spaceId: String,
    query: NoteQuery? = null,
): Flow<List<Note>> = invalidationTracker.createFlow("notes", "note_tags", "tags").map {
    // 正文与所有批次共用读快照，避免并发写入使筛选条件与展示的标签不一致。
    withReadTransaction {
        noteDao().loadNotes(spaceId, query)
    }
}.distinctUntilChanged().flowOn(Dispatchers.Default)

// 时间线与无条件搜索覆盖当前空间全部笔记，直接扫描关联表，省去逐批绑定所有 ID 的开销。
private suspend fun NoteDao.loadNotes(spaceId: String, query: NoteQuery?): List<Note> {
    val notes = if (query == null) timeline(spaceId) else with(query) {
        search(spaceId, keyword, fromMs, untilMs, untagged, tagIds.toList(), tagIds.size)
    }
    if (notes.isEmpty()) return emptyList()
    val all = query == null || query == NoteQuery()
    val untagged = query?.untagged == true
    val batchSize = if (all || untagged) notes.size else TAG_BATCH_SIZE
    val context = currentCoroutineContext()
    val result = ArrayList<Note>(notes.size)
    for (start in notes.indices step batchSize) {
        context.ensureActive()
        val batch = notes.subList(start, minOf(start + batchSize, notes.size))
        val rows = when {
            all -> allNoteTags(spaceId)
            untagged -> emptyList()
            else -> tagsForNotes(spaceId, batch.map { it.id })
        }
        val tags = rows.groupBy({ it.noteId }, { Tag(it.tagId, it.tagName) })
        // 按原查询顺序装配，兼容时间线升序和搜索倒序。无关联的笔记也要保留。
        for (note in batch) {
            context.ensureActive()
            result.add(Note(note.id, note.body, note.createdAtMs, note.updatedAtMs, tags[note.id].orEmpty()))
        }
    }
    return result
}

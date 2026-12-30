package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import com.lazynotes.shared.tags.MAX_NOTE_TAGS
import com.lazynotes.shared.tags.isValidNoteBody
import com.lazynotes.shared.tags.isValidTagName
import com.lazynotes.shared.tags.tagNameKey

/** 仅在外层写事务内使用，按删除、标签、笔记的依赖顺序直接写 DAO，绝不生成上传操作。 */
internal class RemotePageWriter(
    private val notes: NoteDao,
    private val sync: SyncDao,
    private val spaceId: String,
) {
    /** 有本地待发版本时暂停推进，上传后重新拉取，避免旧操作重放回执吞掉较新远端修改。 */
    suspend fun canApply(page: PullPage): Boolean {
        for (row in page.changes + page.tags) {
            if (!row.deleted && !removed(row) && sync.hasOperation(
                    spaceId,
                    row.entityType,
                    row.entityId
                )
            ) return false
        }
        return true
    }

    suspend fun apply(page: PullPage, delete: suspend (RemoteChange) -> Unit) {
        val rows = page.changes + page.tags
        for (row in rows) if (row.deleted) delete(row)
        for (row in rows) {
            if (!row.deleted && row.entityType == SyncEntityType.TAG && !removed(row)) writeTag(row)
        }
        for (row in page.changes) {
            if (!row.deleted && row.entityType == SyncEntityType.NOTE && !removed(row)) writeNote(
                row
            )
        }
    }

    private suspend fun removed(row: RemoteChange) =
        sync.isTombstoned(spaceId, row.entityType, row.entityId)

    private suspend fun writeTag(row: RemoteChange) {
        val name = requireNotNull(row.name)
        require(name.isValidTagName())
        val key = tagNameKey(name)
        // 增量页只包含最终版本，旧名称可能要到下一页才释放。始终按 ID 写入，同名只在读取时合并。
        if (notes.applyRemoteTagUpdate(spaceId, row.entityId, name, key) == 0) {
            notes.insertTag(TagEntity(spaceId, row.entityId, name, key))
        }
    }

    private suspend fun writeNote(row: RemoteChange) {
        val body = requireNotNull(row.body)
        val created = requireNotNull(row.createdAtMs)
        val updated = requireNotNull(row.updatedAtMs)
        val ids = requireNotNull(row.tagIds)
        require(body.isValidNoteBody() && ids.size <= MAX_NOTE_TAGS && ids.all { it.isNotBlank() })
        require(ids.distinct().size == ids.size)
        val resolved = linkedSetOf<String>()
        for (id in ids) {
            if (sync.isTombstoned(spaceId, SyncEntityType.TAG, id)) continue
            // 未见到标签或其删除记录时整页回滚，后续重新请求补齐，不能永久丢弃关联。
            resolved += checkNotNull(notes.findTagEntity(spaceId, id)).id
        }
        if (notes.applyRemoteNoteUpdate(spaceId, row.entityId, body, updated) == 0) {
            notes.insert(NoteEntity(spaceId, row.entityId, body, created, updated))
        }
        notes.unlink(spaceId, row.entityId)
        if (resolved.isNotEmpty()) {
            notes.link(
                resolved.mapIndexed { position, id ->
                    NoteTagEntity(
                        spaceId,
                        row.entityId,
                        id,
                        position
                    )
                }
            )
        }
    }
}

package com.lazynotes.shared.sync

/** 按冻结快照判断依赖。后续标签修正可以越过等待中的笔记，同一笔记的修改必须保序。 */
internal fun nextAfterRejection(queue: List<SyncOperationEntity>): SyncOperationEntity? {
    val rejectedTags =
        queue.filter { SyncOpStatus.isolated(it.status) && it.entityType == SyncEntityType.TAG }
            .mapTo(mutableSetOf()) { it.entityId }
    val waitingNotes = mutableSetOf<String>()
    for (op in queue) {
        if (SyncOpStatus.isolated(op.status)) continue
        if (op.entityType == SyncEntityType.NOTE && op.action == SyncAction.UPSERT) {
            if (op.entityId in waitingNotes) continue
            val snapshot = SyncPayloadCodec.decodeNote(checkNotNull(op.payloadJson))
            if (snapshot.tagIds.any { it in rejectedTags }) {
                waitingNotes += op.entityId
                continue
            }
        }
        return op
    }
    return null
}

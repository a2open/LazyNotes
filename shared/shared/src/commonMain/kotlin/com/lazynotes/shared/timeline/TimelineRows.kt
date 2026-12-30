package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note

/**
 * 在页面主线程合并 Room 查询与临时笔记。展示行只保存在 TimelineState，
 * 局部更新接收当前行列表，避免另存一份过期快照。
 */
internal class TimelineRows(private val clock: TimelineClock) {
    private var notes = emptyList<Note>()
    private var failedIds = emptySet<String>()
    private val inserts = PendingInserts()

    /** 先移除查询已包含的临时记录，保证同一笔记只出现一次。 */
    fun receive(
        list: List<Note>,
        current: List<NoteRow>,
        failed: Set<String> = emptySet()
    ): List<NoteRow> {
        // 无关表更新可能触发等价查询。Note 的相等性覆盖标签 ID、名称和顺序。
        val unchanged = failedIds == failed
        failedIds = failed
        if (list == notes) return if (unchanged) current else markFailures(current)
        notes = list
        inserts.reconcile(list)
        return rebuild()
    }

    fun rebuild(): List<NoteRow> {
        val rows = clock.calendar.rows(inserts.merge(notes), inserts)
        return if (failedIds.isEmpty()) rows else markFailures(rows)
    }

    // 单独的队列更新复用未变化行，不重新格式化时间或转换标签。
    private fun markFailures(rows: List<NoteRow>) = rows.map { row ->
        val failed = row.saveStatus == SaveStatus.Saved && row.id in failedIds
        if (row.syncFailed == failed) row
        else NoteRow(
            row.id,
            row.body,
            row.createdAtMs,
            row.timeLabel,
            row.saveStatus,
            row.tags,
            failed
        )
    }

    fun status(id: String): SaveStatus = inserts.status(id)

    fun failed(id: String): PendingNote? = inserts.failed(id)

    /** 常规发送复用历史行，设备时间回拨时重新排序并计算相邻时间头。 */
    fun append(current: List<NoteRow>, pending: PendingNote): List<NoteRow> {
        inserts.begin(pending)
        val note = pending.note
        val last = current.lastOrNull()?.createdAtMs
        if (last != null && last > note.createdAtMs) return rebuild()
        return current + clock.calendar.pendingRow(note, last, pending.names)
    }

    /** 只替换目标行。查询已接管或用户已移除时，忽略迟到的进度及结果。 */
    fun updateStatus(current: List<NoteRow>, id: String, status: SaveStatus): List<NoteRow>? {
        if (!inserts.update(id, status)) return null
        val index = current.indexOfLast { it.id == id }
        if (index < 0) return null
        val row = current[index]
        return current.toMutableList().apply {
            this[index] = NoteRow(id, row.body, row.createdAtMs, row.timeLabel, status, row.tags)
        }
    }

    /** 若删除发生在首次查询到新增 ID 之前，需主动移除临时行，普通删除仍由查询刷新。 */
    fun removeTemporary(current: List<NoteRow>, id: String): List<NoteRow> =
        if (inserts.remove(id)) rebuild() else current
}

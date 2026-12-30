package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note

/** 失败重试沿用首次解析的正文与名称，不重新读取草稿。 */
internal data class PendingNote(val note: Note, val names: List<String>)

/**
 * 暂存已发送、尚未出现在 Room 查询结果中的新笔记，让用户能立即看到气泡并继续输入。
 *
 * 写入成功和查询刷新可能先后到达。即使写入已成功，也要暂时保留原笔记，
 * 否则用旧查询结果重建时间线时，刚发送的气泡会消失。查询返回相同 ID 后，
 * [reconcile] 移除临时记录，此后只展示数据库中的那一条。
 *
 * 写入失败时保留原文供手动重试，不回填输入框，以免覆盖下一条草稿。
 * 仅由 [TimelineStore] 在主线程访问，随页面 Store 销毁，未保存内容不会跨进程恢复。
 */
internal class PendingInserts {
    private data class Entry(val pending: PendingNote, val status: SaveStatus)

    // 按 ID 独立跟踪连续发送的笔记，同一毫秒发送的临时记录保持插入顺序。
    private val entries = linkedMapOf<String, Entry>()

    /** 首次发送时记录原笔记，重试只更新状态。 */
    fun begin(pending: PendingNote) {
        entries[pending.note.id] = Entry(pending, SaveStatus.Pending)
    }

    /** 查询接管前用首次解析的名称展示标签，接管后使用数据库中的标签。 */
    fun names(id: String): List<String> = entries[id]?.pending?.names.orEmpty()

    /** 仅失败项允许重试，复用首次提交的笔记和标签名。 */
    fun failed(id: String): PendingNote? =
        entries[id]?.takeIf { it.status == SaveStatus.Failed }?.pending

    /** 对时间线中的行，未命中临时记录表示该行来自 Room，按已保存展示。 */
    fun status(id: String): SaveStatus = entries[id]?.status ?: SaveStatus.Saved

    /** 查询先返回或记录已删除时返回 false，让调用方忽略迟到的写入回调。 */
    fun update(id: String, status: SaveStatus): Boolean {
        val entry = entries[id] ?: return false
        entries[id] = entry.copy(status = status)
        return true
    }

    /** 仅清理内存记录。用户确认丢弃失败气泡时无需操作数据库。 */
    fun remove(id: String): Boolean = entries.remove(id) != null

    /** 收到新查询结果时，在 [merge] 前按 ID 移除已入库的临时记录，避免重复气泡。 */
    fun reconcile(notes: List<Note>) {
        if (entries.isEmpty()) return
        for (note in notes) {
            entries.remove(note.id)
            if (entries.isEmpty()) break
        }
    }

    /** 将临时笔记合入最近一次已完成 [reconcile] 的查询结果，供时间线渲染。 */
    fun merge(notes: List<Note>): List<Note> {
        if (entries.isEmpty()) return notes
        val combined = notes + entries.values.map { it.pending.note }
        // 时间回拨或较早的失败气泡夹在已保存记录之间时，按原创建时间合并。
        return combined.sortedBy { it.createdAtMs }
    }
}

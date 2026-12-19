package com.lazynotes.shared.timeline

enum class TimelineError { ReadFailed, WriteFailed, MissingNote }
enum class ConfirmationKind { DiscardInput, Delete }

class Confirmation internal constructor(val kind: ConfirmationKind, val id: String)

class NoteRow internal constructor(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val timeLabel: String?,
)

@ConsistentCopyVisibility
data class TimelineState internal constructor(
    val rows: List<NoteRow> = emptyList(),
    val loading: Boolean = true,
    val input: String = "",
    val editingId: String? = null,
    val writing: Boolean = false,
    val confirmation: Confirmation? = null,
    internal val readFailed: Boolean = false,
    internal val actionError: TimelineError? = null,
    val scrollTargetId: String? = null,
    val editingTargetMissing: Boolean = false,
) {
    // 重试读取仅清除读取错误，不能覆盖并发写入的失败结果。
    val error: TimelineError? get() = if (readFailed) TimelineError.ReadFailed else actionError
    val title: String get() = "懒人笔记"
    val canWrite: Boolean get() = !loading && !readFailed &&
        !writing && confirmation == null
    val canSubmit: Boolean get() = canWrite && !editingTargetMissing && input.isNotBlank()
    val isEmpty: Boolean get() = rows.isEmpty() && !loading && !readFailed

    // Swift 可以通过索引读取行，无需依赖泛型集合的导出方式。
    val rowCount: Int get() = rows.size
    fun rowAt(index: Int): NoteRow = rows[index]
}

package com.lazynotes.shared.timeline

/** 时间线页面的错误类型：读取失败、写入失败、目标笔记已不存在。 */
enum class TimelineError { ReadFailed, WriteFailed, MissingNote }

/** 需要用户二次确认的操作类型。 */
enum class ConfirmationKind { DiscardInput, Delete }

/** 待确认弹窗状态，[id] 为将要编辑或删除的笔记 ID。 */
class Confirmation internal constructor(val kind: ConfirmationKind, val id: String)

/** 供 UI 渲染的单条时间线记录；[timeLabel] 为 null 表示与上一条合并隐藏时间头。 */
class NoteRow internal constructor(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val timeLabel: String?,
)

/** 时间线页面的不可变快照状态；仅允许由 `TimelineStore` 内部创建和更新。 */
@ConsistentCopyVisibility
data class TimelineState internal constructor(
    val rows: List<NoteRow> = emptyList(),
    val loading: Boolean = true,
    val input: String = "",
    /** 非空表示当前处于编辑既有笔记模式，为空表示新建模式。 */
    val editingId: String? = null,
    val writing: Boolean = false,
    val confirmation: Confirmation? = null,
    /** 读取错误与操作错误分开保存，避免读取恢复时误清写入失败状态。 */
    internal val readFailed: Boolean = false,
    internal val actionError: TimelineError? = null,
    /** 一次性滚动目标，UI 完成滚动后需调用 `acknowledgeScroll` 确认清除。 */
    val scrollTargetId: String? = null,
) {
    // 重试读取仅清除读取错误，不能覆盖并发写入的失败结果。
    val error: TimelineError? get() = if (readFailed) TimelineError.ReadFailed else actionError
    val title: String get() = "懒人笔记"
    /** 是否允许发起编辑或删除等交互（不含提交校验）。 */
    val canWrite: Boolean get() = !loading && !readFailed &&
        !writing && confirmation == null
    /** 是否允许提交当前草稿（新建或保存编辑）。 */
    val canSubmit: Boolean get() = canWrite && input.isNotBlank()
    /** 仅在加载完成且读取成功时，空列表才视为真正的空态。 */
    val isEmpty: Boolean get() = rows.isEmpty() && !loading && !readFailed

    // Swift 可以通过索引读取行，无需依赖泛型集合的导出方式。
    val rowCount: Int get() = rows.size
    fun rowAt(index: Int): NoteRow = rows[index]
}

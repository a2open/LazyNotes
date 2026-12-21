package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteRepository
import com.lazynotes.shared.tags.parseNewNote
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * 时间线页面状态机，每个页面独占一个 Store。
 * 平台需在主线程创建和调用所有公开方法；数据库线程调度由仓储层负责。
 * 页面销毁时必须调用 [close]，关闭后 Store 进入终态，后续写入和发布均为空操作。
 * [state] 本身不会随 [close] 结束，订阅方需自行取消收集任务（如 Swift `Task` 或 Android 生命周期协程）。
 */
class TimelineStore internal constructor(
    parent: CoroutineScope,
    private val repository: suspend () -> NoteRepository,
    calendarAt: (Long) -> TimelineCalendar,
    /** 主线程同步替换原生草稿，普通输入无需回传。 */
    private val replaceDraft: (String) -> Unit,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val newId: () -> String = { Uuid.random().toString() },
) {
    // 使用 SupervisorJob 隔离单次订阅/写入异常，同时在 parent 取消时联动回收。
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + lifetime)
    private val mutable = MutableStateFlow(TimelineState())
    /**
     * 只读时间线状态流。Android 直接按生命周期收集；iOS 通过 Swift Export 使用 `.value` 和 `.asAsyncSequence()`。
     * 注意：[close] 仅停止后续状态发布，不会结束该流，订阅方离开页面时仍需取消收集任务。
     */
    val state: StateFlow<TimelineState> = mutable.asStateFlow()
    /** 当前最新的不可变状态快照。 */
    val snapshot: TimelineState get() = mutable.value
    private val clock = TimelineClock(scope, now, calendarAt, ::refreshRows)
    private val timelineRows = TimelineRows(clock)
    private val writer = TimelineWriter(scope)
    private var observation: Job? = null
    // 延迟初始化并复用仓储实例，避免重试读取时重复打开数据源。
    private var source: NoteRepository? = null
    // 仅在首次收到列表时自动滚动到最新一条，后续刷新不抢占用户滚动位置。
    private var firstList = true
    private var highlight: Job? = null

    init {
        observe()
    }

    /** 终止所有监听、写入与午夜定时任务；关闭后不可复用。不会结束 [state]，外部订阅需自行取消。 */
    fun close() = lifetime.cancel()

    private fun publish(next: TimelineState, newDraft: String? = null) {
        if (!lifetime.isActive) return
        // 重选同一条笔记时快照可能相等，直接通知输入框，避免依赖 StateFlow 再次发射。
        if (newDraft != null) replaceDraft(newDraft)
        mutable.value = next
    }

    private fun observe() {
        observation?.cancel()
        observation = flow {
            val repo = source ?: repository().also { source = it }
            emitAll(repo.observeTimeline())
        }
            .catch {
                if (currentCoroutineContext().isActive) {
                    publish(snapshot.copy(loading = false, readFailed = true))
                }
            }
            .onEach { list ->
                if (currentCoroutineContext().isActive) receive(list)
            }
            .launchIn(scope)
    }

    /** 仅在当前处于读取失败且未在加载时重新订阅时间线。 */
    fun retryRead() {
        if (!snapshot.readFailed || snapshot.loading) return
        publish(snapshot.copy(loading = true))
        observe()
    }

    private fun receive(list: List<Note>) {
        val old = snapshot
        // 仅首屏列表自动定位到末尾，后续数据变更保留既有滚动目标。
        val target = old.scrollRequest ?: if (firstList) list.lastOrNull()?.let {
            ScrollRequest(it.id, ScrollMode.Tail)
        } else null
        val rows = timelineRows.receive(list, old.rows)
        val missing = target != null && rows.none { it.id == target.id }
        firstList = false
        publish(old.copy(
            rows = rows, loading = false, scrollRequest = target?.takeUnless { missing },
            actionError = if (missing && target.mode == ScrollMode.Locate) TimelineError.MissingNote else old.actionError,
            highlightedId = old.highlightedId?.takeIf { id -> rows.any { it.id == id } },
            // 读取恢复仅清除 readFailed，保留可能存在的并发写入错误。
            readFailed = false,
        ))
    }

    /** 切换编辑前按 [hasDraft] 判断是否确认丢弃，纯空白也算已有草稿。 */
    fun requestEdit(id: String, hasDraft: Boolean) {
        val old = snapshot
        if (!old.canWrite || timelineRows.status(id) != SaveStatus.Saved) return
        // 点击当前正在编辑的笔记时直接重载原文，无需再次弹出放弃确认。
        if (old.editingId != id && hasDraft) {
            publish(old.copy(confirmation = Confirmation(ConfirmationKind.DiscardInput, id)))
        } else loadEditor(id)
    }

    private fun loadEditor(id: String) {
        val note = snapshot.rows.find { it.id == id && it.saveStatus == SaveStatus.Saved }
        if (note == null) {
            publish(snapshot.copy(confirmation = null, actionError = TimelineError.MissingNote))
            return
        }
        publish(snapshot.copy(editingId = id, confirmation = null, actionError = null), newDraft = note.body)
    }

    /** 退出编辑模式并清空输入与关联错误；与仅关闭弹窗的 [dismiss] 不同。 */
    fun cancelEdit() {
        val old = snapshot
        if (old.editingId == null || old.writing || old.confirmation != null) return
        publish(old.copy(editingId = null, actionError = null), newDraft = "")
    }

    /** 请求删除指定笔记，进入删除确认弹窗状态。 */
    fun requestDelete(id: String) {
        val status = timelineRows.status(id)
        if (status != SaveStatus.Saved && status != SaveStatus.Failed) return
        if (snapshot.canWrite) publish(snapshot.copy(confirmation = Confirmation(ConfirmationKind.Delete, id)))
    }

    /** 仅关闭当前待确认弹窗，不改动输入草稿或编辑态。 */
    fun dismiss() = publish(snapshot.copy(confirmation = null))

    /** 确认执行当前待确认操作（放弃草稿切换编辑，或删除笔记）。 */
    fun confirm() {
        val old = snapshot
        val pending = old.confirmation ?: return
        if (old.loading || old.readFailed || old.writing) return
        val id = pending.id
        if (pending.kind == ConfirmationKind.DiscardInput) {
            loadEditor(id)
        } else if (timelineRows.failed(id) != null) {
            // 未落库的失败项只从页面移除，保留当前输入和编辑目标。
            publish(old.copy(
                rows = timelineRows.removeTemporary(old.rows, id), confirmation = null,
                scrollRequest = old.scrollRequest?.takeUnless { it.id == id },
            ))
        } else if (old.rows.none { it.id == id }) {
            // 弹窗期间目标可能已被外部删除，提前拦截并提示缺失。
            publish(old.copy(confirmation = null, actionError = TimelineError.MissingNote))
        } else {
            write(id, Write.Delete) { delete(id) }
        }
    }

    /** 新建仅解析一次，编辑原样保留井号和既有标签。 */
    fun submit(text: String) {
        val old = snapshot
        if (!lifetime.isActive || !old.canWrite || text.isBlank()) return
        val editing = old.editingId
        val timestamp = now()
        if (editing == null) {
            val parsed = parseNewNote(text) ?: return
            submitNewNote(PendingNote(Note(newId(), parsed.body, timestamp), parsed.tagNames))
        } else {
            write(editing, Write.Edit) { edit(editing, text, timestamp) }
        }
    }

    private fun submitNewNote(pending: PendingNote) {
        val repo = source ?: return
        val old = snapshot
        // 仅首次发送清空输入并定位，保存回调不得覆盖下一条草稿。
        publish(old.copy(
            rows = timelineRows.append(old.rows, pending),
            scrollRequest = ScrollRequest(pending.note.id, ScrollMode.Tail),
            highlightedId = null,
            actionError = null,
        ), newDraft = "")
        writer.insert(repo, pending, ::updateStatus)
    }

    /** 仅重试指定失败项，复用原 ID、正文与创建时间，不接触当前草稿。 */
    fun retrySave(id: String) {
        if (!lifetime.isActive || !snapshot.canWrite) return
        val repo = source ?: return
        val pending = timelineRows.failed(id) ?: return
        // 同步切换状态，避免异步写入开始前重复点击。
        updateStatus(id, SaveStatus.Pending)
        writer.insert(repo, pending, ::updateStatus)
    }

    private fun updateStatus(id: String, status: SaveStatus) {
        val old = snapshot
        val updated = timelineRows.updateStatus(old.rows, id, status) ?: return
        publish(old.copy(rows = updated))
    }

    private enum class Write { Edit, Delete }

    // 先锁定再启动协程。先到的查询可能已经替换了列表，完成时只修改最新快照中的操作字段。
    private fun write(
        id: String,
        kind: Write,
        operation: suspend NoteRepository.() -> Boolean,
    ) {
        val repo = source ?: return
        publish(snapshot.copy(writing = true, confirmation = null, actionError = null))
        writer.writeExisting({ repo.operation() }) { error ->
            val current = snapshot
            val deleted = kind == Write.Delete && error == null
            // 删除回调先到时结束搜索定位；查询先到时保留它已经发布的缺失提示。
            val target = current.scrollRequest
            val lostTarget = deleted && target?.id == id && target.mode == ScrollMode.Locate
            // 删除其他笔记保留输入，编辑目标已不存在时退出编辑。
            val clear = error != TimelineError.WriteFailed && current.editingId == id
            publish(current.copy(
                rows = if (deleted) timelineRows.removeTemporary(current.rows, id) else current.rows,
                writing = false,
                editingId = if (clear) null else current.editingId,
                actionError = if (lostTarget) TimelineError.MissingNote else error ?: current.actionError,
                scrollRequest = target?.takeUnless { deleted && it.id == id },
            ), newDraft = if (clear) "" else null)
        }
    }

    /** 用户选择优先于首页默认滚动。读取失败时保留目标，等待重试。 */
    fun locateNote(id: String) {
        val old = snapshot
        highlight?.cancel()
        val missing = !old.loading && !old.readFailed && old.rows.none { it.id == id }
        publish(old.copy(
            scrollRequest = if (missing) null else ScrollRequest(id, ScrollMode.Locate),
            highlightedId = null,
            actionError = if (missing) TimelineError.MissingNote else null,
        ))
    }

    /** 原生列表发起定位后回执目标 ID，避免清掉更新的其他笔记目标；[ScrollMode.Locate] 随即触发短暂高亮。 */
    fun acknowledgeScroll(id: String) {
        val old = snapshot
        val target = old.scrollRequest ?: return
        if (target.id != id || old.rows.none { it.id == target.id }) return
        val isLocate = target.mode == ScrollMode.Locate
        if (isLocate && (old.loading || old.readFailed)) return
        publish(old.copy(scrollRequest = null, highlightedId = target.id.takeIf { isLocate }))
        if (isLocate) {
            highlight?.cancel()
            highlight = scope.launch {
                delay(1500.milliseconds)
                publish(snapshot.copy(highlightedId = null))
            }
        }
    }

    /** 平台在恢复前台或系统时区变化时调用；跨午夜即使没有新笔记也要重算时间标签。 */
    fun refreshTime() {
        if (!lifetime.isActive) return
        clock.refresh()
        refreshRows()
    }

    private fun refreshRows() {
        publish(snapshot.copy(rows = timelineRows.rebuild()))
    }
}

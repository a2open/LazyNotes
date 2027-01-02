package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteRepository
import com.lazynotes.shared.tags.isValidNoteBody
import com.lazynotes.shared.tags.parseNewNote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNHide
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

/**
 * 每个时间线页面独占一个 Store，在主线程创建和调用，数据库调度由仓储负责。
 * 页面销毁时调用 [close]，并取消页面自行启动的 [state] 收集任务。
 */
@KNExportClass(exportAll = true)
class TimelineStore internal constructor(
    parent: CoroutineScope,
    private val repository: suspend () -> NoteRepository,
    calendarAt: (Long) -> TimelineCalendar,
    /** 主线程同步替换原生草稿，普通输入无需回传。 */
    replaceDraft: (String) -> Unit,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val newId: () -> String = { Uuid.random().toString() },
    /** 云端同步失败时唤醒当前账号笔记与标签推拉的回调；游客态或测试默认空操作。 */
    onRequestNoteSync: () -> Unit = {},
) {
    // 使用 SupervisorJob 隔离单次订阅/写入异常，同时在 parent 取消时联动回收。
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])

    /** 鸿蒙状态订阅随 Store 一起取消。 */
    internal val scope = CoroutineScope(parent.coroutineContext + lifetime)

    /** 关闭时解除对原生页面的引用。 */
    private var draftCallback: ((String) -> Unit)? = replaceDraft
    private var noteSyncCallback: (() -> Unit)? = onRequestNoteSync
    private val mutable = MutableStateFlow(TimelineState())

    /** [close] 停止发布但不会结束状态流。Android 和 iOS 需自行取消收集，鸿蒙桥接订阅随 Store 关闭。 */
    @KNHide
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

    /** 取消内部订阅、写入和定时任务，解除草稿回调。关闭后不再写入或发布状态。 */
    fun close() {
        draftCallback = null
        noteSyncCallback = null
        lifetime.cancel()
    }

    private fun publish(next: TimelineState, newDraft: String? = null) {
        if (!lifetime.isActive) return
        mutable.value = next
        // 先更新快照，再同步回填。重选同一条笔记时快照可能相等，仍需通知输入框。
        if (newDraft != null) draftCallback?.invoke(newDraft)
    }

    private fun observe() {
        observation?.cancel()
        observation = flow {
            val repo = source ?: repository().also { source = it }
            emitAll(
                combine(
                    repo.observeTimeline(),
                    repo.observeFailedNotes()
                ) { notes, failed -> notes to failed }
            )
        }
            .catch {
                if (currentCoroutineContext().isActive) {
                    publish(snapshot.copy(loading = false, readFailed = true))
                }
            }
            .onEach { (list, failed) ->
                if (currentCoroutineContext().isActive) receive(list, failed)
            }
            .launchIn(scope)
    }

    /** 仅在当前处于读取失败且未在加载时重新订阅时间线。 */
    fun retryRead() {
        if (!snapshot.readFailed || snapshot.loading) return
        publish(snapshot.copy(loading = true))
        observe()
    }

    private fun receive(list: List<Note>, failed: Set<String>) {
        val old = snapshot
        // 仅首屏列表自动定位到末尾，后续数据变更保留既有滚动目标。
        val target = old.scrollRequest ?: if (firstList) list.lastOrNull()?.let {
            ScrollRequest(it.id, ScrollMode.Tail)
        } else null
        val rows = timelineRows.receive(list, old.rows, failed)
        val missing = target != null && rows.none { it.id == target.id }
        firstList = false
        publish(
            old.copy(
                rows = rows, loading = false, scrollRequest = target?.takeUnless { missing },
                actionError = if (missing && target.mode == ScrollMode.Locate) TimelineError.MissingNote else old.actionError,
                highlightedId = old.highlightedId?.takeIf { id -> rows.any { it.id == id } },
                // 读取恢复仅清除 readFailed，保留可能存在的并发写入错误。
                readFailed = false,
            )
        )
    }

    /**
     * 切换到另一条笔记且已有草稿时请求确认。重选当前笔记会直接回填原文。
     * @param hasDraft 输入框含任意字符时传 true，纯空白也算草稿。
     */
    fun requestEdit(id: String, hasDraft: Boolean) {
        val old = snapshot
        if (!old.canWrite || timelineRows.status(id) != SaveStatus.Saved) return
        if (old.editingId != id && hasDraft) {
            publish(old.copy(confirmation = Confirmation(id)))
        } else loadEditor(id)
    }

    private fun loadEditor(id: String) {
        val note = snapshot.rows.find { it.id == id && it.saveStatus == SaveStatus.Saved }
        if (note == null) {
            publish(snapshot.copy(confirmation = null, actionError = TimelineError.MissingNote))
            return
        }
        publish(
            snapshot.copy(editingId = id, confirmation = null, actionError = null),
            newDraft = note.body
        )
    }

    /** 退出编辑模式并清空输入与关联错误；与仅关闭弹窗的 [dismiss] 不同。 */
    fun cancelEdit() {
        val old = snapshot
        if (old.editingId == null || old.writing || old.confirmation != null) return
        publish(old.copy(editingId = null, actionError = null), newDraft = "")
    }

    /** 长按菜单直接删除。尚未入库的失败气泡只从当前页面移除。 */
    fun requestDelete(id: String) {
        val old = snapshot
        if (!lifetime.isActive || !old.canWrite) return
        when (old.rows.firstOrNull { it.id == id }?.saveStatus) {
            SaveStatus.Saved -> write(id, Write.Delete) { delete(id) }
            SaveStatus.Failed -> publish(
                old.copy(
                    rows = timelineRows.removeTemporary(old.rows, id),
                    scrollRequest = old.scrollRequest?.takeUnless { it.id == id },
                )
            )

            SaveStatus.Pending, SaveStatus.Saving, null -> return
        }
    }

    /** 仅关闭当前待确认弹窗，不改动输入草稿或编辑态。 */
    fun dismiss() = publish(snapshot.copy(confirmation = null))

    /** 放弃当前输入并切换到待编辑的笔记。 */
    fun confirm() {
        val old = snapshot
        val pending = old.confirmation ?: return
        if (old.loading || old.readFailed || old.writing) return
        loadEditor(pending.id)
    }

    /** 新建仅解析一次，编辑原样保留井号和既有标签。 */
    fun submit(text: String) {
        val old = snapshot
        if (!lifetime.isActive || !old.canWrite) return
        val editing = old.editingId
        if (editing == null) {
            val parsed = parseNewNote(text) ?: return
            submitNewNote(PendingNote(Note(newId(), parsed.body, now()), parsed.tagNames))
        } else {
            // 编辑只修改字面正文，已有标签由标签面板单独管理。
            if (!text.isValidNoteBody()) return
            val timestamp = now()
            write(editing, Write.Edit) { edit(editing, text, timestamp) }
        }
    }

    private fun submitNewNote(pending: PendingNote) {
        val repo = source ?: return
        val old = snapshot
        // 仅首次发送清空输入并定位，保存回调不得覆盖下一条草稿。
        publish(
            old.copy(
                rows = timelineRows.append(old.rows, pending),
                scrollRequest = ScrollRequest(pending.note.id, ScrollMode.Tail),
                highlightedId = null,
                actionError = null,
            ),
            newDraft = ""
        )
        writer.insert(repo, pending, ::updateStatus)
    }

    /** 仅重试本地新建失败的笔记，沿用原 ID、正文、标签和创建时间。 */
    fun retrySave(id: String) {
        if (!lifetime.isActive || !snapshot.canWrite) return
        val repo = source ?: return
        val pending = timelineRows.failed(id) ?: return
        // 同步切换状态，避免异步写入开始前重复点击。
        updateStatus(id, SaveStatus.Pending)
        writer.insert(repo, pending, ::updateStatus)
    }

    /** 云端同步失败时唤醒当前账号的笔记与标签推拉，不重复写入本地。 */
    fun retrySync() {
        if (!lifetime.isActive) return
        noteSyncCallback?.invoke()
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
            publish(
                current.copy(
                    rows = if (deleted) timelineRows.removeTemporary(
                        current.rows,
                        id
                    ) else current.rows,
                    writing = false,
                    editingId = if (clear) null else current.editingId,
                    actionError = if (lostTarget) TimelineError.MissingNote else error
                        ?: current.actionError,
                    scrollRequest = target?.takeUnless { deleted && it.id == id },
                ),
                newDraft = if (clear) "" else null
            )
        }
    }

    /** 用户选择优先于首页默认滚动。读取失败时保留目标，等待重试。 */
    fun locateNote(id: String) {
        val old = snapshot
        highlight?.cancel()
        val missing = !old.loading && !old.readFailed && old.rows.none { it.id == id }
        publish(
            old.copy(
                scrollRequest = if (missing) null else ScrollRequest(id, ScrollMode.Locate),
                highlightedId = null,
                actionError = if (missing) TimelineError.MissingNote else null,
            )
        )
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

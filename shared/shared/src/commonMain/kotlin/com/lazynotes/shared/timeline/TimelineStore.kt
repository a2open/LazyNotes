package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteRepository
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val calendarAt: (Long) -> TimelineCalendar,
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
    // 最近一次查询返回的原始笔记列表，用于编辑载入、存在性校验和时间标签重算。
    private var notes = emptyList<Note>()
    private val inserts = PendingInserts()
    private var calendar = calendarAt(now())
    private var midnight: Job? = null
    private var observation: Job? = null
    // 延迟初始化并复用仓储实例，避免重试读取时重复打开数据源。
    private var source: NoteRepository? = null
    // 仅在首次收到列表时自动滚动到最新一条，后续刷新不抢占用户滚动位置。
    private var firstList = true

    init {
        scheduleMidnight()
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
        observation = scope.launch {
            try {
                val repo = source ?: repository().also { source = it }
                repo.observeTimeline().collect { list ->
                    if (isActive) receive(list)
                }
            } catch (e: CancellationException) {
                // 协程取消必须继续上抛，不能误转为读取失败。
                throw e
            } catch (_: Exception) {
                if (isActive) publish(snapshot.copy(loading = false, readFailed = true))
            }
        }
    }

    /** 仅在当前处于读取失败且未在加载时重新订阅时间线。 */
    fun retryRead() {
        if (!snapshot.readFailed || snapshot.loading) return
        publish(snapshot.copy(loading = true))
        observe()
    }

    private fun receive(list: List<Note>) {
        val old = snapshot
        notes = list
        inserts.reconcile(list)
        // 仅首屏列表自动定位到末尾，后续数据变更保留既有滚动目标。
        val target = if (firstList) list.lastOrNull()?.id else old.scrollTargetId
        firstList = false
        publish(old.copy(
            rows = visibleRows(), loading = false, scrollTargetId = target,
            // 读取恢复仅清除 readFailed，保留可能存在的并发写入错误。
            readFailed = false,
        ))
    }

    private fun visibleRows() = calendar.rows(inserts.merge(notes), inserts)

    /** 切换编辑前按 [hasDraft] 判断是否确认丢弃，纯空白也算已有草稿。 */
    fun requestEdit(id: String, hasDraft: Boolean) {
        val old = snapshot
        if (!old.canWrite || inserts.status(id) != SaveStatus.Saved) return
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
        val status = inserts.status(id)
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
        } else if (inserts.failed(id) != null) {
            // 未落库的失败项只从页面移除，保留当前输入和编辑目标。
            inserts.remove(id)
            publish(old.copy(
                rows = visibleRows(), confirmation = null,
                scrollTargetId = old.scrollTargetId?.takeUnless { it == id },
            ))
        } else if (old.rows.none { it.id == id }) {
            // 弹窗期间目标可能已被外部删除，提前拦截并提示缺失。
            publish(old.copy(confirmation = null, actionError = TimelineError.MissingNote))
        } else {
            write(id, Write.Delete) { delete(id) }
        }
    }

    /** 提交点击时的原始正文，拒绝纯空白，保留有效正文的换行和缩进。 */
    fun submit(text: String) {
        val old = snapshot
        if (!old.canWrite || text.isBlank()) return
        val editing = old.editingId
        val timestamp = now()
        if (editing == null) {
            insert(Note(newId(), text, timestamp), retry = false)
        } else {
            write(editing, Write.Edit) { edit(editing, text, timestamp) }
        }
    }

    /** 仅重试指定失败项，复用原 ID、正文与创建时间，不接触当前草稿。 */
    fun retrySave(id: String) {
        if (!snapshot.canWrite) return
        insert(inserts.failed(id) ?: return, retry = true)
    }

    private fun insert(note: Note, retry: Boolean) {
        val repo = source ?: return
        if (!lifetime.isActive) return
        val id = note.id
        if (retry) {
            updateStatus(id, SaveStatus.Pending)
        } else {
            inserts.begin(note)
            // 先发布气泡并同步清空本次输入，后续回调不能改动下一条草稿。
            val old = snapshot
            val last = old.rows.lastOrNull()?.createdAtMs
            val rows = if (last == null || last <= note.createdAtMs) {
                old.rows + calendar.pendingRow(note, last)
            } else visibleRows()
            publish(old.copy(rows = rows, scrollTargetId = id, actionError = null), newDraft = "")
        }
        scope.launch {
            val progress = launch {
                delay(300.milliseconds)
                updateStatus(id, SaveStatus.Saving)
            }
            val result = try {
                repo.insert(note)
                SaveStatus.Saved
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SaveStatus.Failed
            } finally {
                progress.cancel()
            }
            if (isActive) updateStatus(id, result)
        }
    }

    private fun updateStatus(id: String, status: SaveStatus) {
        if (!inserts.update(id, status)) return
        val old = snapshot
        val index = old.rows.indexOfLast { it.id == id }
        if (index < 0) return
        // 仅替换目标行，避免重复计算整条时间线的日期标签。
        val row = old.rows[index]
        val rows = old.rows.toMutableList()
        rows[index] = NoteRow(id, row.body, row.createdAtMs, row.timeLabel, status)
        publish(old.copy(rows = rows))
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
        scope.launch {
            val result = try {
                if (repo.operation()) null else TimelineError.MissingNote
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                TimelineError.WriteFailed
            }
            val current = snapshot
            // 写入成功或目标已不存在时，若操作的是当前编辑项则清空草稿与编辑态；删除其他笔记时保留当前草稿。
            val clear = (result == null || result == TimelineError.MissingNote) &&
                (kind != Write.Delete || id == current.editingId)
            // 删除后的查询可能先返回且从未包含新增 ID，此时不会再有查询移除临时气泡。
            val removedTemporary = kind == Write.Delete && result == null && inserts.remove(id)
            publish(current.copy(
                rows = if (removedTemporary) visibleRows() else current.rows,
                writing = false,
                editingId = if (clear) null else current.editingId,
                actionError = result,
                // 删除了当前待滚动目标时将其清除。
                scrollTargetId = when {
                    result == null && kind == Write.Delete && current.scrollTargetId == id -> null
                    else -> current.scrollTargetId
                },
            ), newDraft = if (clear) "" else null)
        }
    }

    /** UI 完成滚动后确认消费目标；临时气泡也可以完成定位。 */
    fun acknowledgeScroll(id: String) {
        if (snapshot.scrollTargetId == id && snapshot.rows.any { it.id == id }) {
            publish(snapshot.copy(scrollTargetId = null))
        }
    }

    /** 平台在恢复前台或系统时区变化时调用；跨午夜即使没有新笔记也要重算时间标签。 */
    fun refreshTime() {
        calendar = calendarAt(now())
        publish(snapshot.copy(rows = visibleRows()))
        scheduleMidnight()
    }

    private fun scheduleMidnight() {
        midnight?.cancel()
        midnight = scope.launch {
            // 下界保护为 1ms，防止系统时钟回拨或已越过日界时产生零/负延迟的忙循环。
            delay((calendar.tomorrowStartMs - now()).coerceAtLeast(1L).milliseconds)
            refreshTime()
        }
    }
}

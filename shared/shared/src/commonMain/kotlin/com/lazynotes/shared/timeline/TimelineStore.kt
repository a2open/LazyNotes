package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteRepository
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimelineSubscription internal constructor(private val job: Job) {
    fun cancel() = job.cancel()
}

/** 页面独占一个 Store。平台在主线程创建和调用，数据库调度由仓储负责。 */
class TimelineStore internal constructor(
    parent: CoroutineScope,
    private val repository: suspend () -> NoteRepository,
    private val calendarAt: (Long) -> TimelineCalendar,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val newId: () -> String = { Uuid.random().toString() },
) {
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + lifetime)
    private val mutable = MutableStateFlow(TimelineState())
    internal val states: StateFlow<TimelineState> = mutable.asStateFlow()
    val snapshot: TimelineState get() = mutable.value
    private var notes = emptyList<Note>()
    private var calendar = calendarAt(now())
    private var midnight: Job? = null
    private var observation: Job? = null
    private var source: NoteRepository? = null
    private var firstList = true
    private var deletingId: String? = null

    init {
        scheduleMidnight()
        observe()
    }

    // 首次回调在订阅时立即交付。取消句柄只停止这个订阅。
    fun watch(listener: (TimelineState) -> Unit): TimelineSubscription =
        TimelineSubscription(scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (isActive) states.collect { listener(it) }
        })

    fun close() = lifetime.cancel()

    private fun publish(next: TimelineState) {
        if (lifetime.isActive) mutable.value = next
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
                throw e
            } catch (_: Exception) {
                if (isActive) publish(snapshot.copy(loading = false, readFailed = true))
            }
        }
    }

    fun retryRead() {
        if (!snapshot.readFailed || snapshot.loading) return
        publish(snapshot.copy(loading = true))
        observe()
    }

    private fun receive(list: List<Note>) {
        val old = snapshot
        notes = list
        val missing = old.editingTargetMissing || (old.editingId != null &&
            old.editingId != deletingId && list.none { it.id == old.editingId })
        val target = if (firstList) list.lastOrNull()?.id else old.scrollTargetId
        firstList = false
        publish(old.copy(
            rows = calendar.rows(list), loading = false, scrollTargetId = target,
            editingTargetMissing = missing,
            readFailed = false,
            actionError = if (missing) TimelineError.MissingNote else old.actionError,
        ))
    }

    fun changeInput(text: String) {
        if (!snapshot.writing && snapshot.confirmation == null) publish(snapshot.copy(input = text))
    }

    fun requestEdit(id: String) {
        val old = snapshot
        if (!old.canWrite) return
        if (old.editingId != id && old.input.isNotEmpty()) {
            publish(old.copy(confirmation = Confirmation(ConfirmationKind.DiscardInput, id)))
        } else loadEditor(id)
    }

    private fun loadEditor(id: String) {
        val note = notes.find { it.id == id }
        if (note == null) {
            publish(snapshot.copy(confirmation = null, actionError = TimelineError.MissingNote))
            return
        }
        publish(snapshot.copy(editingId = id, input = note.body, confirmation = null,
            editingTargetMissing = false, actionError = null))
    }

    fun cancelEdit() {
        val old = snapshot
        if (old.editingId == null || old.writing || old.confirmation != null) return
        publish(old.copy(input = "", editingId = null, editingTargetMissing = false,
            actionError = null))
    }

    fun requestDelete(id: String) {
        if (snapshot.canWrite) publish(snapshot.copy(confirmation = Confirmation(ConfirmationKind.Delete, id)))
    }

    fun dismiss() = publish(snapshot.copy(confirmation = null))

    fun confirm() {
        val old = snapshot
        val pending = old.confirmation ?: return
        if (old.loading || old.readFailed || old.writing) return
        val id = pending.id
        if (pending.kind == ConfirmationKind.DiscardInput) {
            loadEditor(id)
        } else if (notes.none { it.id == id }) {
            publish(old.copy(confirmation = null, actionError = TimelineError.MissingNote))
        } else {
            write(id, Write.Delete) { delete(id) }
        }
    }

    fun submit() {
        val old = snapshot
        if (!old.canSubmit) return
        val editing = old.editingId
        val id = editing ?: newId()
        val timestamp = now()
        write(id, if (editing == null) Write.Insert else Write.Edit) {
            if (editing == null) {
                insert(Note(id, old.input, timestamp))
                true
            } else edit(id, old.input, timestamp)
        }
    }

    private enum class Write { Insert, Edit, Delete }

    // 先锁定再启动协程。先到的查询可能已经替换了列表，完成时只修改最新快照中的操作字段。
    private fun write(
        id: String,
        kind: Write,
        operation: suspend NoteRepository.() -> Boolean,
    ) {
        val repo = source ?: return
        if (kind == Write.Delete) deletingId = id
        publish(snapshot.copy(writing = true, confirmation = null, actionError = null))
        scope.launch {
            val result = try {
                if (repo.operation()) null else TimelineError.MissingNote
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                TimelineError.WriteFailed
            } finally {
                deletingId = null
            }
            val current = snapshot
            val clear = result == null && (kind != Write.Delete || id == current.editingId)
            val missing = !clear && (current.editingTargetMissing ||
                (current.editingId == id && (result == TimelineError.MissingNote || notes.none { it.id == id })))
            publish(current.copy(
                writing = false,
                input = if (clear) "" else current.input,
                editingId = if (clear) null else current.editingId,
                editingTargetMissing = missing,
                actionError = if (missing) TimelineError.MissingNote else result,
                scrollTargetId = when {
                    result == null && kind == Write.Insert -> id
                    result == null && kind == Write.Delete && current.scrollTargetId == id -> null
                    else -> current.scrollTargetId
                },
            ))
        }
    }

    fun acknowledgeScroll(id: String) {
        if (snapshot.scrollTargetId == id && notes.any { it.id == id }) {
            publish(snapshot.copy(scrollTargetId = null))
        }
    }

    // 平台在恢复前台或系统时区变化时调用。跨午夜即使没有新笔记也要刷新。
    fun refreshTime() {
        calendar = calendarAt(now())
        publish(snapshot.copy(rows = calendar.rows(notes)))
        scheduleMidnight()
    }

    private fun scheduleMidnight() {
        midnight?.cancel()
        midnight = scope.launch {
            delay((calendar.tomorrowStartMs - now()).coerceAtLeast(1L))
            refreshTime()
        }
    }
}

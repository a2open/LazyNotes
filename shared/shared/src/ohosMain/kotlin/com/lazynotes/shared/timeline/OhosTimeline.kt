package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.platform.ohosCalendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportFunction
import org.cpf.kotlin.akinterop.annotation.KNExportInterface

/** 会话存活期间在主线程同步替换草稿，暂停状态订阅不影响回填。 */
@KNExportInterface(exportAll = true)
fun interface TimelineDraftCallback {
    /** 空串表示清空。重选同一笔记时可能只有这次回调。 */
    fun onReplaceDraft(text: String)
}

/** 页面可见期间在主线程接收状态。 */
@KNExportInterface(exportAll = true)
fun interface TimelineObserver {
    /** 直接交付共享快照，调用方可用 [TimelineState.sharesRowsWith] 跳过重复的列表转换。 */
    fun onStateChanged(state: TimelineState)
}

/**
 * 鸿蒙页面独占的时间线会话。ArkUI 在主线程创建、订阅和调用，销毁时必须调用 [close]。
 * 关闭后停止回调，操作无效。
 *
 * @param dir 应用持久目录。
 * @param replaceDraft 会话级草稿回调，由 Store 在发布编辑状态前同步调用。
 */
@KNExportClass(exportAll = true)
class OhosTimelineSession(dir: String, replaceDraft: TimelineDraftCallback) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    /** 创建时固定游客空间，关闭时断开引用，避免 ArkTS 代理继续持有整页笔记。 */
    private var store: TimelineStore? = TimelineStore(
        parent = scope,
        repository = { notesRepository(dir, NoteSpace.Guest) },
        calendarAt = ::ohosCalendar,
        replaceDraft = replaceDraft::onReplaceDraft,
    )

    /** 每次调用独立订阅，首帧可能同步交付。关闭后返回空句柄，不再回调。 */
    fun observe(observer: TimelineObserver): FlowSubscription =
        store?.state?.observe(scope, observer::onStateChanged) ?: FlowSubscription {}

    /** 页面恢复或系统时区变化时，重算时间标签并重新安排午夜刷新。 */
    fun refreshTime() { store?.refreshTime() }

    /** 按当前模式新建笔记或保存编辑正文。 */
    fun submit(text: String) { store?.submit(text) }

    /** 请求编辑目标笔记，输入框包含空白时也视为已有草稿。 */
    fun requestEdit(id: String, hasDraft: Boolean) { store?.requestEdit(id, hasDraft) }

    /** 放弃编辑，切回新建。 */
    fun cancelEdit() { store?.cancelEdit() }

    /** 删除笔记或移除未写入的失败项。 */
    fun requestDelete(id: String) { store?.requestDelete(id) }

    /** 确认放弃当前草稿并回填待编辑的正文。 */
    fun confirm() { store?.confirm() }

    /** 关闭放弃确认并保留输入。 */
    fun dismiss() { store?.dismiss() }

    /** 按原 ID 重试保存失败的笔记。 */
    fun retrySave(id: String) { store?.retrySave(id) }

    /** 仓储读取失败后重新订阅。 */
    fun retryRead() { store?.retryRead() }

    /** 只消费与列表实际定位目标匹配的滚动请求。 */
    fun acknowledgeScroll(id: String) { store?.acknowledgeScroll(id) }

    /** 取消订阅、写入和跨日定时器，释放持有草稿回调的 Store。可重复调用。 */
    fun close() {
        val current = store ?: return
        store = null
        current.close()
        scope.cancel()
    }
}

/** 供 ArkTS 读取的输入反馈。没有计数或提示时 [counter] 为空串。 */
@KNExportClass(exportAll = true)
class TimelineFeedback(
    val canSubmit: Boolean,
    val showSubmit: Boolean,
    val counter: String,
    val warning: Boolean,
    val tagsOnly: Boolean,
)

/** 复用三端的输入反馈计算，保持现有 ArkTS 类型和空串约定。 */
@KNExportFunction
fun timelineInputFeedback(text: String, editing: Boolean): TimelineFeedback = with(composerFeedback(text, editing)) {
    TimelineFeedback(canSubmit, showSubmit, counter.orEmpty(), warning, tagsOnly)
}

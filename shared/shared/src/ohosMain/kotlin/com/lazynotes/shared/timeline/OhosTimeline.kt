package com.lazynotes.shared.timeline

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.currentNotesSource
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.platform.ohosCalendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/**
 * 主线程为页面创建当前空间的时间线，退出时调用 [TimelineStore.close]。
 * @param accountStore 进程级账号会话；为空时按游客空间运行。
 * @param replaceDraft 更新快照后同步回填草稿，隐藏页面时仍有效。空串表示清空，重选同一笔记时可能只有这次回调。
 */
@KNExportFunction
fun createTimelineStore(
    accountStore: AccountStore?,
    replaceDraft: (String) -> Unit,
): TimelineStore = TimelineStore(
    parent = CoroutineScope(Dispatchers.Main.immediate),
    repository = currentNotesSource(accountStore),
    calendarAt = ::ohosCalendar,
    replaceDraft = replaceDraft,
    onRequestNoteSync = { accountStore?.requestNoteSync() },
)

/** 主线程独立订阅，首帧可能同步交付。页面隐藏时取消句柄，Store 关闭后停止所有回调。 */
@KNExportFunction
fun observeTimeline(store: TimelineStore, observer: (TimelineState) -> Unit): FlowSubscription =
    store.state.observe(store.scope, observer)

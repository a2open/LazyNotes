package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.platform.ohosCalendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/**
 * 主线程为页面创建游客时间线，退出时调用 [TimelineStore.close]。
 * @param dir 应用持久目录。
 * @param replaceDraft 发布状态前同步回填草稿，隐藏页面时仍有效。空串表示清空，重选同一笔记时可能只有这次回调。
 */
@KNExportFunction
fun createTimelineStore(dir: String, replaceDraft: (String) -> Unit): TimelineStore =
    TimelineStore(
        parent = CoroutineScope(Dispatchers.Main.immediate),
        repository = { notesRepository(dir, NoteSpace.Guest) },
        calendarAt = ::ohosCalendar,
        replaceDraft = replaceDraft,
    )

/** 主线程独立订阅，首帧可能同步交付。页面隐藏时取消句柄，Store 关闭后停止所有回调。 */
@KNExportFunction
fun observeTimeline(store: TimelineStore, observer: (TimelineState) -> Unit): FlowSubscription =
    store.state.observe(store.scope, observer)

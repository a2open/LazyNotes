package com.lazynotes.shared.timeline

import com.lazynotes.shared.account.ohosAccount
import com.lazynotes.shared.notes.currentNotesSource
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.platform.ohosCalendar
import com.lazynotes.shared.profile.ProfileIdentity
import com.lazynotes.shared.profile.toProfileIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/**
 * 主线程为页面创建当前空间的时间线，退出时调用 [TimelineStore.close]。
 * @param replaceDraft 更新快照后同步回填草稿，隐藏页面时仍有效。空串表示清空，重选同一笔记时可能只有这次回调。
 */
@KNExportFunction
fun createTimelineStore(replaceDraft: (String) -> Unit): TimelineStore =
    TimelineStore(
        parent = CoroutineScope(Dispatchers.Main.immediate),
        repository = currentNotesSource(),
        calendarAt = ::ohosCalendar,
        replaceDraft = replaceDraft,
    )

/** 主线程独立订阅，首帧可能同步交付。页面隐藏时取消句柄，Store 关闭后停止所有回调。 */
@KNExportFunction
fun observeTimeline(store: TimelineStore, observer: (TimelineState) -> Unit): FlowSubscription =
    store.state.observe(store.scope, observer)

/** 主线程独立观察已保存的资料，避免改昵称或头像触发整表跨语言读取。隐藏时取消。 */
@KNExportFunction
fun observeTimelineIdentity(
    store: TimelineStore,
    observer: (ProfileIdentity) -> Unit,
): FlowSubscription = ohosAccount.state.observe(store.scope) { observer(it.toProfileIdentity()) }

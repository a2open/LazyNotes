package com.lazynotes.shared.search

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.currentNotesSource
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.platform.ohosCalendar
import com.lazynotes.shared.platform.ohosStartOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 主线程创建当前空间的检索会话，传入标签 ID 时首轮查询即应用预选，空值表示不限标签。 */
@KNExportFunction
fun createSearchStore(
    accountStore: AccountStore?,
    initialTagId: String?,
): SearchStore {
    val source = currentNotesSource(accountStore)
    return SearchStore(
        parent = CoroutineScope(Dispatchers.Main.immediate),
        repository = source,
        tags = source,
        calendar = SearchCalendar(::ohosCalendar, ::ohosStartOf),
        initialTagId = initialTagId,
    )
}

/** 主线程交付检索快照，首帧可能同步到达。隐藏时退订，出栈时关闭会话。 */
@KNExportFunction
fun observeSearch(store: SearchStore, observer: (SearchState) -> Unit): FlowSubscription =
    store.state.observe(store.scope, observer)

/** 将系统选择器的公历分量传给共享层，月份从 1 开始，切换时区后仍表示同一日期。 */
@KNExportFunction
fun searchDay(year: Int, month: Int, day: Int): SearchDay = SearchDay(year, month, day)

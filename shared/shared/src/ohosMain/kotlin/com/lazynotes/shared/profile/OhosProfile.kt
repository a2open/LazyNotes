package com.lazynotes.shared.profile

import com.lazynotes.shared.account.ohosAccount
import com.lazynotes.shared.notes.currentNotesSource
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 主线程为个人主页创建会话，与时间线共用进程库，退出时关闭。 */
@KNExportFunction
fun createProfileStore(): ProfileStore = ProfileStore(
    parent = CoroutineScope(Dispatchers.Main.immediate),
    statsRepository = currentNotesSource(),
    session = ohosAccount.session,
)

/** 主线程交付同一快照中的统计和身份，首帧可能同步到达。页面隐藏时取消订阅，关闭会话后停止回调。 */
@KNExportFunction
fun observeProfile(
    store: ProfileStore,
    observer: (ProfileStats, ProfileIdentity) -> Unit,
): FlowSubscription = store.state.observe(store.scope) { observer(it.stats, it.identity) }

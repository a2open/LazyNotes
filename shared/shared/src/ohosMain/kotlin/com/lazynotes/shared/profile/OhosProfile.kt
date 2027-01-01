package com.lazynotes.shared.profile

import com.lazynotes.shared.account.ohosAccount
import com.lazynotes.shared.notes.currentNotesSource
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 主线程创建页面独占会话，个人信息页传入 false 跳过统计订阅，退出时关闭。 */
@KNExportFunction
fun createProfileStore(observeStats: Boolean): ProfileStore = ProfileStore(
    parent = CoroutineScope(Dispatchers.Main.immediate),
    statsRepository = currentNotesSource(),
    session = ohosAccount.session,
    service = ohosAccount.profileService,
    discardCachedAvatar = ohosAccount.discardCachedAvatar,
    subscribeStats = observeStats,
)

/** 主线程交付资料和编辑快照，首帧可能同步到达。页面隐藏时取消订阅，关闭会话后停止回调。 */
@KNExportFunction
fun observeProfile(
    store: ProfileStore,
    observer: (ProfileState) -> Unit,
): FlowSubscription = store.state.observe(store.scope, observer)

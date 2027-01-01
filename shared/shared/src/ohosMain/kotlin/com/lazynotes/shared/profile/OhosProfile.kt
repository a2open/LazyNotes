package com.lazynotes.shared.profile

import com.lazynotes.shared.account.ohosAccount
import com.lazynotes.shared.notes.clearAccountNotes
import com.lazynotes.shared.notes.currentNotesSource
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 主线程为每页创建独立会话。仅主页订阅统计，个人信息页不参与退出流程。 */
@KNExportFunction
fun createProfileStore(observeStats: Boolean, observeExitDialogs: Boolean): ProfileStore = ProfileStore(
    parent = CoroutineScope(Dispatchers.Main.immediate),
    statsRepository = currentNotesSource(),
    session = ohosAccount.session,
    service = ohosAccount.profileService,
    exitCoordinator = ohosAccount.exits.takeIf { observeExitDialogs },
    onClearLocalAccountData = ::clearAccountNotes,
    discardCachedAvatar = ohosAccount.discardCachedAvatar,
    onRequestSync = ohosAccount::requestSync,
    subscribeStats = observeStats,
)

/** 主线程交付资料和编辑快照，首帧可能同步到达。页面隐藏时取消订阅，关闭会话后停止回调。 */
@KNExportFunction
fun observeProfile(
    store: ProfileStore,
    observer: (ProfileState) -> Unit,
): FlowSubscription = store.state.observe(store.scope, observer)

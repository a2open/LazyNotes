package com.lazynotes.shared.profile

import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 主线程为游客个人主页创建会话，与时间线共用持久目录 [dir] 的进程库，退出时关闭。 */
@KNExportFunction
fun createProfileStore(dir: String): ProfileStore = ProfileStore(
    parent = CoroutineScope(Dispatchers.Main.immediate),
    statsRepository = { notesRepository(dir, NoteSpace.Guest) },
    session = null,
)

/** 主线程只交付统计，首帧可能同步到达。页面隐藏时取消订阅，关闭会话后停止回调。 */
@KNExportFunction
fun observeProfileStats(store: ProfileStore, observer: (ProfileStats) -> Unit): FlowSubscription =
    store.state.observe(store.scope) { observer(it.stats) }

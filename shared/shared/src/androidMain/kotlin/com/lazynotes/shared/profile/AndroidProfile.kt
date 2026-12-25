package com.lazynotes.shared.profile

import android.content.Context
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.clearAccountNotes
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 仅删除位于应用私有 `cache/avatars` 目录下的临时缩略图，避免误删外部文件。 */
internal fun deleteCachedAvatarFile(context: Context, path: String) {
    val file = File(path)
    if (file.parentFile == File(context.applicationContext.cacheDir, "avatars")) file.delete()
}

/**
 * 个人主页及子页状态机入口：按需订阅当前空间统计与账号退出协调器，资料变更统一回写 [accountStore]。
 *
 * @param observeStats 是否订阅本地笔记与标签统计；个人信息、设置与账号安全页传 false 避免重复查询。
 * @param observeExitDialogs 是否订阅退出登录与注销弹层；仅资料编辑页传 false 避免离页触发退出协调器清理。
 */
fun createProfileStore(
    context: Context,
    parent: CoroutineScope,
    accountStore: AccountStore? = null,
    onRequestSync: () -> Unit = { accountStore?.requestSync() },
    observeStats: Boolean = true,
    observeExitDialogs: Boolean = true,
): ProfileStore {
    val app = context.applicationContext
    val space = accountStore?.state?.value.noteSpace()
    return ProfileStore(
        parent = CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        statsRepository = { notesRepository(app, space) },
        session = accountStore?.session,
        exitCoordinator = accountStore?.exits.takeIf { observeExitDialogs },
        onClearLocalAccountData = { userId -> clearAccountNotes(app, userId) },
        discardCachedAvatar = { path -> deleteCachedAvatarFile(app, path) },
        onRequestSync = onRequestSync,
        subscribeStats = observeStats,
    )
}

package com.lazynotes.shared.profile

import android.content.Context
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 个人主页入口：统计订阅进程级本地库，可选关联进程级 [accountStore] 发布资料变更。 */
fun createProfileStore(
    context: Context,
    parent: CoroutineScope,
    accountStore: AccountStore? = null,
    onRequestSync: () -> Unit = { accountStore?.requestSync() },
): ProfileStore {
    val app = context.applicationContext
    val space = accountStore?.state?.value.noteSpace()
    return ProfileStore(
        parent = CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        statsRepository = { notesRepository(app, space) },
        session = accountStore?.session,
        exitCoordinator = accountStore?.exits,
        discardCachedAvatar = { path ->
            val file = File(path)
            if (file.parentFile == File(app.cacheDir, "avatars")) file.delete()
        },
        onRequestSync = onRequestSync,
    )
}

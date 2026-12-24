package com.lazynotes.shared.profile

import android.content.Context
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.notesRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 个人主页入口：统计订阅进程级本地库，可选关联进程级 [accountStore] 发布资料变更。 */
fun createProfileStore(
    context: Context,
    parent: CoroutineScope,
    accountStore: AccountStore? = null,
    onRequestSync: () -> Unit = {},
): ProfileStore {
    val app = context.applicationContext
    return ProfileStore(
        parent = CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        statsRepository = { notesRepository(app) },
        session = accountStore?.session,
        exitCoordinator = accountStore?.exits,
        discardCachedAvatar = { path ->
            val file = File(path)
            if (file.parentFile == File(app.cacheDir, "avatars")) file.delete()
        },
        onRequestSync = onRequestSync,
    )
}

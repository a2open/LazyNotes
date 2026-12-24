package com.lazynotes.shared.account

import android.content.Context
import com.lazynotes.shared.notes.syncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 绑定应用级作用域。环境 ID 为空时保持游客模式，不访问存储或网络。 */
fun createAccountStore(
    context: Context,
    parent: CoroutineScope,
    environment: String = DEVELOPMENT_ENVIRONMENT
): AccountStore {
    val app = context.applicationContext
    return buildAccountStore(
        CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        environment,
        AndroidSessionVault(app, environment),
        openSync = { syncRepository(app, it) },
    )
}

package com.lazynotes.shared.account

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 绑定应用级作用域。环境 ID 为空时保持游客模式，不访问存储或网络。 */
fun createAccountStore(
    context: Context,
    parent: CoroutineScope,
    environment: String = DEVELOPMENT_ENVIRONMENT
): AccountStore =
    buildAccountStore(
        CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        environment,
        AndroidSessionVault(context.applicationContext, environment),
    )

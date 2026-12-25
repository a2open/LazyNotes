package com.lazynotes.shared.account

import android.content.Context
import com.lazynotes.shared.notes.guestMergeCoordinator
import com.lazynotes.shared.notes.syncRepository
import com.lazynotes.shared.profile.AndroidAvatarFileStore
import com.lazynotes.shared.profile.deleteCachedAvatarFile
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
        openMerge = { guestMergeCoordinator(app, it) },
        discardCachedAvatar = { path -> deleteCachedAvatarFile(app, path) },
        avatarFiles = AndroidAvatarFileStore(app),
        profileStorage = AndroidProfileSnapshotStorage(app, environment),
        deviceId = { androidDeviceId(app) },
    )
}

/** 创建登录/注册页面独占的 [AuthStore]，绑定页面作用域与进程级 [accountStore]。 */
fun createAuthStore(
    context: Context,
    parent: CoroutineScope,
    accountStore: AccountStore?,
    initialMode: AuthMode = AuthMode.Login,
): AuthStore {
    val app = context.applicationContext
    return AuthStore(
        parent = CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        accountStore = accountStore,
        initialMode = initialMode,
        discardCachedAvatar = { path -> deleteCachedAvatarFile(app, path) },
    )
}

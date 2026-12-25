package com.lazynotes.shared.account

import com.lazynotes.shared.notes.guestMergeCoordinator
import com.lazynotes.shared.notes.syncRepository
import com.lazynotes.shared.profile.IosAvatarFileStore
import com.lazynotes.shared.profile.deleteIosCachedAvatarFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** iOS 应用级会话入口。 */
object IosAccount {
    /** 使用当前构建配置的 CloudBase 环境 ID 创建应用级会话；未配置时保持游客模式。 */
    fun createDevelopmentStore(): AccountStore = create(DEVELOPMENT_ENVIRONMENT)

    /** 主线程创建，环境 ID 为空时保持游客模式。应用释放实例时调用 close。 */
    fun create(environment: String): AccountStore =
        buildAccountStore(
            CoroutineScope(Dispatchers.Main.immediate),
            environment,
            IosSessionVault(environment),
            openSync = ::syncRepository,
            openMerge = ::guestMergeCoordinator,
            discardCachedAvatar = ::deleteIosCachedAvatarFile,
            avatarFiles = IosAvatarFileStore,
            profileStorage = IosProfileSnapshotStorage(environment),
            deviceId = ::iosDeviceId,
        )

    /** 创建登录/注册页面独占的 [AuthStore]；显式参数列表以便 Swift Export 生成稳定签名。 */
    fun createAuth(accountStore: AccountStore?, initialMode: AuthMode): AuthStore =
        AuthStore(
            parent = CoroutineScope(Dispatchers.Main.immediate),
            accountStore = accountStore,
            initialMode = initialMode,
            discardCachedAvatar = ::deleteIosCachedAvatarFile,
        )
}

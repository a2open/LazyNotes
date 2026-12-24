package com.lazynotes.shared.account

import com.lazynotes.shared.notes.syncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** iOS 应用级会话入口。 */
object IosAccount {
    /** 仅供调试构建使用本地绑定，未配置时保持游客模式。 */
    fun createDevelopmentStore(): AccountStore = create(DEVELOPMENT_ENVIRONMENT)

    /** 主线程创建，环境 ID 为空时保持游客模式。应用释放实例时调用 close。 */
    fun create(environment: String): AccountStore =
        buildAccountStore(
            CoroutineScope(Dispatchers.Main.immediate),
            environment,
            IosSessionVault(environment),
            openSync = ::syncRepository,
        )
}

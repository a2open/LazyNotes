package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.configureCloudBase
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.platform.ohosEnvironment
import com.lazynotes.shared.profile.OhosAvatarFileStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.curl.Curl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

// 多个页面与 Ability 共用进程会话。网络引擎仍由 CloudBaseClient 在首次请求时创建。
private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

internal val ohosAccount by lazy {
    val avatars = OhosAvatarFileStore(ohosEnvironment.cacheDir)
    buildAccountStore(
        parent = applicationScope,
        environment = DEVELOPMENT_ENVIRONMENT,
        vault = ProcessSessionVault(),
        avatarFiles = avatars,
        discardCachedAvatar = avatars::discard,
        deviceId = ::ohosDeviceId,
        clientFactory = ::ohosCloudBaseHttpClient,
    )
}

/** 使用系统根证书目录，保留 Curl 的证书链和主机名校验。 */
internal fun ohosCloudBaseHttpClient() = HttpClient(Curl) {
    configureCloudBase()
    engine { caPath = "/etc/security/certificates" }
}

/** 只维持进程内会话。接入冷启动恢复前不向磁盘写入凭据。 */
internal class ProcessSessionVault : SessionVault {
    private var session: String? = null

    override fun read(): String? = session

    override fun write(value: String) {
        session = value
    }

    override fun clear() {
        session = null
    }
}

/** 主线程查询当前构建是否启用认证，未配置环境时隐藏游客入口。 */
@KNExportFunction
fun isAuthConfigured(): Boolean = ohosAccount.isConfigured

/** 根导航在主线程订阅，首次就绪和会话切换时重建页面，根组件销毁时取消。 */
@KNExportFunction
fun observeSessionNavigation(observer: (SessionNavigationState) -> Unit): FlowSubscription =
    ohosAccount.navigation.observe(applicationScope, observer)

/** 主线程创建页面独占的登录表单，注册模式由页面内切换，出栈时关闭。 */
@KNExportFunction
fun createAuthStore(): AuthStore = AuthStore(applicationScope, ohosAccount)

/** 主线程订阅只读表单，隐藏时退订，恢复时从当前倒计时和输入继续。 */
@KNExportFunction
fun observeAuth(store: AuthStore, observer: (AuthState) -> Unit): FlowSubscription =
    store.state.observe(store.scope, observer)

package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.configureCloudBase
import com.lazynotes.shared.notes.guestMergeCoordinator
import com.lazynotes.shared.notes.syncRepository
import com.lazynotes.shared.platform.FlowSubscription
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.platform.ohosEnvironment
import com.lazynotes.shared.profile.OhosAvatarFileStore
import com.lazynotes.shared.profile.ProfileIdentity
import com.lazynotes.shared.profile.toProfileIdentity
import io.ktor.client.HttpClient
import io.ktor.client.engine.curl.Curl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 主线程创建进程级账号会话协调器；未配置环境时保持游客模式。应用释放实例时调用 [AccountStore.close]。 */
@KNExportFunction
fun createAccountStore(): AccountStore {
    val avatars = OhosAvatarFileStore(ohosEnvironment.cacheDir)
    return buildAccountStore(
        parent = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        environment = DEVELOPMENT_ENVIRONMENT,
        vault = OhosSessionVault(DEVELOPMENT_ENVIRONMENT),
        openSync = ::syncRepository,
        openMerge = ::guestMergeCoordinator,
        profileStorage = OhosProfileSnapshotStorage(ohosEnvironment.filesDir, DEVELOPMENT_ENVIRONMENT),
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

/** 根导航在主线程订阅，首次就绪和会话切换时重建页面，根组件销毁时取消。 */
@KNExportFunction
fun observeSessionNavigation(
    accountStore: AccountStore,
    observer: (SessionNavigationState) -> Unit,
): FlowSubscription = accountStore.navigation.observe(accountStore.scope, observer)

/** 根页面在主线程订阅游客合并确认弹窗；为空表示无待确认弹窗，根组件销毁时取消。 */
@KNExportFunction
fun observeGuestMergeDialog(
    accountStore: AccountStore,
    observer: (GuestMergeDialogState?) -> Unit,
): FlowSubscription = accountStore.guestMergeDialog.observe(accountStore.scope, observer)

/** 主线程独立观察已保存的个人资料，避免改昵称或头像触发业务列表跨语言读取。隐藏时取消。 */
@KNExportFunction
fun observeAccountIdentity(
    accountStore: AccountStore,
    observer: (ProfileIdentity) -> Unit,
): FlowSubscription = accountStore.state.observe(accountStore.scope) { observer(it.toProfileIdentity()) }

/** 主线程创建页面独占的登录表单，注册模式由页面内切换，出栈时关闭。 */
@KNExportFunction
fun createAuthStore(accountStore: AccountStore?): AuthStore = AuthStore(
    parent = CoroutineScope(Dispatchers.Main.immediate),
    accountStore = accountStore,
    discardCachedAvatar = accountStore?.discardCachedAvatar
        ?: { path -> OhosAvatarFileStore(ohosEnvironment.cacheDir).discard(path) },
)

/** 主线程订阅只读表单，隐藏时退订，恢复时从当前倒计时和输入继续。 */
@KNExportFunction
fun observeAuth(store: AuthStore, observer: (AuthState) -> Unit): FlowSubscription =
    store.state.observe(store.scope, observer)

/** 主线程订阅改密进度，关闭弹窗时取消订阅并释放表单。 */
@KNExportFunction
fun observeChangePassword(
    store: ChangePasswordStore,
    observer: (ChangePasswordState) -> Unit,
): FlowSubscription = store.state.observe(store.scope, observer)

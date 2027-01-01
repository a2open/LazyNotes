package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.configureCloudBase
import com.lazynotes.shared.notes.guestMergeCoordinator
import com.lazynotes.shared.notes.syncRepository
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

/** 回到前台、网络恢复或个人主页手动同步时唤醒账号推拉、离线核验与远端资料回读。 */
@KNExportFunction
fun requestSync() = ohosAccount.requestSync()

/** 时间线点击云端同步失败感叹号时唤醒笔记与标签推拉，不重复回读远端资料。 */
@KNExportFunction
fun requestNoteSync() = ohosAccount.requestNoteSync()

/** 主线程查询当前构建是否启用认证，未配置环境时隐藏游客入口。 */
@KNExportFunction
fun isAuthConfigured(): Boolean = ohosAccount.isConfigured

/** 根导航在主线程订阅，首次就绪和会话切换时重建页面，根组件销毁时取消。 */
@KNExportFunction
fun observeSessionNavigation(observer: (SessionNavigationState) -> Unit): FlowSubscription =
    ohosAccount.navigation.observe(applicationScope, observer)

/** 根页面在主线程订阅游客合并确认弹窗；为空表示无待确认弹窗，根组件销毁时取消。 */
@KNExportFunction
fun observeGuestMergeDialog(
    observer: (GuestMergeDialogState?) -> Unit,
): FlowSubscription = ohosAccount.guestMergeDialog.observe(applicationScope, observer)

/** 确认将本机全部游客笔记迁入当前账号空间。 */
@KNExportFunction
fun confirmGuestMerge() = ohosAccount.confirmGuestMerge()

/** 暂不合并，保留游客笔记在本机游客空间。 */
@KNExportFunction
fun dismissGuestMerge() = ohosAccount.dismissGuestMerge()

/** 主线程创建页面独占的登录表单，注册模式由页面内切换，出栈时关闭。 */
@KNExportFunction
fun createAuthStore(): AuthStore = AuthStore(applicationScope, ohosAccount)

/** 主线程订阅只读表单，隐藏时退订，恢复时从当前倒计时和输入继续。 */
@KNExportFunction
fun observeAuth(store: AuthStore, observer: (AuthState) -> Unit): FlowSubscription =
    store.state.observe(store.scope, observer)

/** 每次打开改密弹窗创建一个会话，绑定当前账号代次。 */
@KNExportFunction
fun createChangePassword(): ChangePasswordStore = ohosAccount.createChangePassword()

/** 主线程订阅改密进度，关闭弹窗时取消订阅并释放表单。 */
@KNExportFunction
fun observeChangePassword(
    store: ChangePasswordStore,
    observer: (ChangePasswordState) -> Unit,
): FlowSubscription = store.state.observe(store.scope, observer)

/** 进入认证页前重新检查当前身份。注销已开始时只能继续清理，不允许切换账号。 */
@KNExportFunction
fun canOpenAuth(): Boolean {
    val account = ohosAccount
    if (!account.isConfigured || account.exits.dialogs.value.deletion != null) return false
    val current = account.state.value
    return current == null || current.access == AccountAccess.ReauthenticationRequired
}

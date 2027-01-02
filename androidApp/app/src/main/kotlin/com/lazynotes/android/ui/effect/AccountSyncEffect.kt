package com.lazynotes.android.ui.effect

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lazynotes.shared.account.AccountStore

/**
 * 账号同步唤醒副作用：在页面回到前台或默认网络重新可用时唤醒 [accountStore] 的推拉任务。
 *
 * @param accountStore 应用级账号协调器；为空（纯游客或未配置云环境）时不注册监听。
 */
@Composable
fun AccountSyncEffect(accountStore: AccountStore?) {
    if (accountStore == null) return

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        accountStore.requestSync()
    }

    val context = LocalContext.current.applicationContext
    DisposableEffect(accountStore, context) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@DisposableEffect onDispose {}
        val mainHandler = Handler(Looper.getMainLooper())
        val callback = object : ConnectivityManager.NetworkCallback() {
            // 初始化时读取当前校验态，避免离线冷启动后再联网时从未收到 onLost 而吞掉首次恢复。
            private var wasUnavailable = !manager.isDefaultNetworkValidated()

            override fun onLost(network: Network) {
                wasUnavailable = true
            }

            override fun onUnavailable() {
                wasUnavailable = true
            }

            override fun onAvailable(network: Network) {
                val validated =
                    manager.getNetworkCapabilities(network)?.isValidatedInternet() == true
                if (!wasUnavailable || !validated) return
                wasUnavailable = false
                mainHandler.post { accountStore.requestSync() }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val validated = networkCapabilities.isValidatedInternet()
                if (!validated) {
                    wasUnavailable = true
                } else if (wasUnavailable) {
                    wasUnavailable = false
                    mainHandler.post { accountStore.requestSync() }
                }
            }
        }
        val registered = runCatching { manager.registerDefaultNetworkCallback(callback) }.isSuccess
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            if (registered) {
                try {
                    manager.unregisterNetworkCallback(callback)
                } catch (_: Exception) {
                }
            }
        }
    }
}

private fun ConnectivityManager.isDefaultNetworkValidated(): Boolean =
    getNetworkCapabilities(activeNetwork)?.isValidatedInternet() == true

private fun NetworkCapabilities.isValidatedInternet(): Boolean =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

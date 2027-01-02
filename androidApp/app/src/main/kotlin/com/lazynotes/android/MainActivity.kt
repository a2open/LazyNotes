package com.lazynotes.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import com.lazynotes.android.core.state.AppContainerOwner
import com.lazynotes.android.core.state.LocalAppContainer
import com.lazynotes.android.core.state.findAppContainer
import com.lazynotes.android.feature.auth.components.GuestMergeDialogCard
import com.lazynotes.android.navigation.LazyNotesApp
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.effect.AccountSyncEffect
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.account.AccountStore

/** 应用主入口：启用边到边显示并挂载导航根容器，业务 ViewModel 由各页面导航作用域按需持有。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LazyNotesTheme {
                val appContainer = application.findAppContainer()
                val accountStore = (application as? AppContainerOwner)?.accountStore
                CompositionLocalProvider(LocalAppContainer provides appContainer) {
                    AccountSyncEffect(accountStore)
                    val navigation = accountStore?.navigation?.collectAsStateWithLifecycle()?.value
                    SessionNavigationHost(
                        isSessionReady = navigation?.isSessionReady ?: true,
                        sessionKey = navigation?.sessionKey,
                    ) {
                        LazyNotesApp()
                        GuestMergeDialogOverlay(accountStore)
                    }
                }
            }
        }
    }
}

/**
 * 会话级导航宿主：本地空间确定后才创建导航和页面模型，切号时一并释放旧页面的作用域。
 *
 * @param isSessionReady 当前账号会话与本地空间是否已就绪；为 false 时仅渲染底色占位。
 * @param sessionKey 会话隔离键，变更时重建子树导航与 `ViewModelStore`。
 */
@Composable
internal fun SessionNavigationHost(
    isSessionReady: Boolean,
    sessionKey: String?,
    content: @Composable () -> Unit,
) {
    if (!isSessionReady) {
        Box(
            Modifier
                .fillMaxSize()
                .background(LocalTimelineColors.current.background)
        )
        return
    }
    key(sessionKey) {
        CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner()) {
            content()
        }
    }
}

@Composable
private fun GuestMergeDialogOverlay(accountStore: AccountStore?) {
    if (accountStore == null) return
    val mergeDialog by accountStore.guestMergeDialog.collectAsStateWithLifecycle()
    val onDismiss = remember(accountStore) { accountStore::dismissGuestMerge }
    val onConfirm = remember(accountStore) { accountStore::confirmGuestMerge }
    mergeDialog?.let { dialog ->
        AppDialogHost(
            canDismiss = dialog.canDismiss,
            onDismiss = onDismiss,
        ) {
            GuestMergeDialogCard(
                dialog = dialog,
                onDismiss = onDismiss,
                onConfirm = onConfirm,
            )
        }
    }
}

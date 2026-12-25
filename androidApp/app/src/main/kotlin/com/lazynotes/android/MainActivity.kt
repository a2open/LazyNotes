package com.lazynotes.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import com.lazynotes.android.feature.auth.components.GuestMergeDialogCard
import com.lazynotes.android.navigation.LazyNotesApp
import com.lazynotes.android.ui.component.AppDialogHost
import com.lazynotes.android.ui.effect.AccountSyncEffect
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.account.AccountStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** 应用主入口：启用边到边显示并挂载导航根容器，业务 ViewModel 由各页面导航作用域按需持有。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LazyNotesTheme {
                val accountStore = application.findAccountStore()
                AccountSyncEffect(accountStore)
                val sessionKey by remember(accountStore) {
                    accountStore?.state?.map { it?.sessionKey }?.distinctUntilChanged() ?: flowOf(null)
                }.collectAsStateWithLifecycle(initialValue = accountStore?.state?.value?.sessionKey)
                // 仅会话代次改变时销毁旧导航作用域，避免资料更新或权限核验触发根部重组。
                key(sessionKey) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner()) {
                        LazyNotesApp()
                    }
                }
                GuestMergeDialogOverlay(accountStore)
            }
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

package com.lazynotes.android.feature.settings

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/** 设置页路由键。 */
@Serializable
internal data object SettingsKey : NavKey

/** 账号与安全页路由键。 */
@Serializable
internal data object AccountSecurityKey : NavKey

/** 向根导航注册设置页路由。 */
internal fun EntryProviderScope<NavKey>.settingsEntry(navigator: AppNavigator) {
    entry<SettingsKey> {
        SettingsRoute(
            onBack = navigator::popBack,
            onOpenAccountSecurity = { navigator.navigate(AccountSecurityKey) },
        )
    }
}

/** 向根导航注册账号与安全页路由。 */
internal fun EntryProviderScope<NavKey>.accountSecurityEntry(navigator: AppNavigator) {
    entry<AccountSecurityKey> {
        AccountSecurityRoute(onBack = navigator::popBack)
    }
}

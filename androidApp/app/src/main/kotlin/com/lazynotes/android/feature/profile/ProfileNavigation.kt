package com.lazynotes.android.feature.profile

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.feature.auth.AuthKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/** 个人主页路由键。 */
@Serializable
internal data object ProfileKey : NavKey

/** 向根导航注册个人主页路由。 */
internal fun EntryProviderScope<NavKey>.profileEntry(navigator: AppNavigator) {
    entry<ProfileKey> {
        ProfileRoute(
            onBack = navigator::popBack,
            onOpenAuth = { register -> navigator.navigate(AuthKey(register)) },
        )
    }
}

package com.lazynotes.android.feature.auth

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/**
 * 登录与注册路由键。
 *
 * @property register 为 `true` 时默认进入创建账号模式，否则进入登录模式。
 */
@Serializable
internal data class AuthKey(val register: Boolean = false) : NavKey

/** 向根导航注册登录与注册路由。 */
internal fun EntryProviderScope<NavKey>.authEntry(navigator: AppNavigator) {
    entry<AuthKey> { key ->
        AuthRoute(
            register = key.register,
            onBack = navigator::popBack,
        )
    }
}

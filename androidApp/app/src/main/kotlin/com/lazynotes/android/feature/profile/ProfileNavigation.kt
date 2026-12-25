package com.lazynotes.android.feature.profile

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.feature.auth.AuthKey
import com.lazynotes.android.feature.search.SearchKey
import com.lazynotes.android.feature.settings.SettingsKey
import com.lazynotes.android.feature.tags.TagManagementKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/** 个人主页路由键。 */
@Serializable
internal data object ProfileKey : NavKey

/** 个人信息（头像、昵称与邮箱）路由键。 */
@Serializable
internal data object ProfileInfoKey : NavKey

/** 向根导航注册个人主页路由。 */
internal fun EntryProviderScope<NavKey>.profileEntry(navigator: AppNavigator) {
    entry<ProfileKey> {
        ProfileRoute(
            onBack = navigator::popBack,
            onOpenProfileInfo = { navigator.navigate(ProfileInfoKey) },
            onOpenAuth = { register -> navigator.navigate(AuthKey(register)) },
            onOpenSearch = { navigator.navigate(SearchKey(initialTagId = null)) },
            onOpenTagManagement = { navigator.navigate(TagManagementKey) },
            onOpenSettings = { navigator.navigate(SettingsKey) },
        )
    }
}

/** 向根导航注册个人信息路由。 */
internal fun EntryProviderScope<NavKey>.profileInfoEntry(navigator: AppNavigator) {
    entry<ProfileInfoKey> {
        ProfileInfoRoute(onBack = navigator::popBack)
    }
}

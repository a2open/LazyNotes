package com.lazynotes.android.feature.search

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/** 组合检索路由键，可选携带预选标签 ID。 */
@Serializable
internal data class SearchKey(val initialTagId: String? = null) : NavKey

/** 向根导航注册组合检索路由。 */
internal fun EntryProviderScope<NavKey>.searchEntry(navigator: AppNavigator) {
    entry<SearchKey> { key ->
        SearchRoute(
            initialTagId = key.initialTagId,
            onBack = navigator::popBack,
            onFinishToTimeline = navigator::popToRoot,
        )
    }
}

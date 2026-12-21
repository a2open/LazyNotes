package com.lazynotes.android.feature.tags

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.feature.search.SearchKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/** 标签管理路由键。 */
@Serializable
internal data object TagManagementKey : NavKey

/** 向根导航注册标签管理路由。 */
internal fun EntryProviderScope<NavKey>.tagManagementEntry(navigator: AppNavigator) {
    entry<TagManagementKey> {
        TagManagementRoute(
            onBack = navigator::popBack,
            onOpenTagSearch = { tagId -> navigator.navigate(SearchKey(initialTagId = tagId)) },
        )
    }
}

package com.lazynotes.android.feature.chatinfo

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.feature.search.SearchKey
import com.lazynotes.android.feature.tags.TagManagementKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/** 聊天信息路由键。 */
@Serializable
internal data object ChatInfoKey : NavKey

/** 向根导航注册聊天信息路由。 */
internal fun EntryProviderScope<NavKey>.chatInfoEntry(navigator: AppNavigator) {
    entry<ChatInfoKey> {
        ChatInfoScreen(
            onBack = navigator::popBack,
            onOpenSearch = { navigator.navigate(SearchKey(initialTagId = null)) },
            onOpenTagManagement = { navigator.navigate(TagManagementKey) },
        )
    }
}

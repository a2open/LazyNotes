package com.lazynotes.android.feature.timeline

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.feature.chatinfo.ChatInfoKey
import com.lazynotes.android.feature.profile.ProfileKey
import com.lazynotes.android.feature.search.SearchKey
import com.lazynotes.android.navigation.AppNavigator
import kotlinx.serialization.Serializable

/** 首页时间线路由键。 */
@Serializable
internal data object TimelineKey : NavKey

/** 向根导航注册首页时间线路由。 */
internal fun EntryProviderScope<NavKey>.timelineEntry(navigator: AppNavigator) {
    entry<TimelineKey> {
        TimelineRoute(
            onOpenProfile = { navigator.navigate(ProfileKey) },
            onOpenSearch = { tagId -> navigator.navigate(SearchKey(initialTagId = tagId)) },
            onOpenChatInfo = { navigator.navigate(ChatInfoKey) },
        )
    }
}

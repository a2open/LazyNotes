package com.lazynotes.android.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.feature.profile.ProfileKey
import com.lazynotes.android.feature.search.SearchKey
import com.lazynotes.android.feature.tags.TagManagementKey
import com.lazynotes.android.feature.timeline.TimelineKey
import org.junit.Assert.assertEquals
import org.junit.Test

class AppNavigatorTest {
    private val stack = NavBackStack<NavKey>(TimelineKey)
    private val navigator = AppNavigator(stack)

    @Test
    fun navigatePreservesOrderAndSearchArguments() {
        navigator.navigate(ProfileKey)
        navigator.navigate(TagManagementKey)
        navigator.navigate(SearchKey(initialTagId = "work"))

        assertEquals(
            listOf(TimelineKey, ProfileKey, TagManagementKey, SearchKey("work")),
            stack.toList()
        )
    }

    @Test
    fun popBackRemovesOnlyTheTopEntry() {
        navigator.navigate(ProfileKey)
        navigator.navigate(SearchKey())

        navigator.popBack()

        assertEquals(listOf(TimelineKey, ProfileKey), stack.toList())
    }

    @Test
    fun popToRootClearsAllIntermediateEntries() {
        navigator.navigate(ProfileKey)
        navigator.navigate(TagManagementKey)
        navigator.navigate(SearchKey("work"))

        navigator.popToRoot()

        assertEquals(listOf(TimelineKey), stack.toList())
    }

    @Test
    fun backOperationsKeepTheRootWhenAlreadyAtHome() {
        navigator.popBack()
        assertEquals(listOf(TimelineKey), stack.toList())

        navigator.popToRoot()
        assertEquals(listOf(TimelineKey), stack.toList())
    }
}

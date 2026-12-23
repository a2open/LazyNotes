package com.lazynotes.android.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.lazynotes.android.feature.chatinfo.ChatInfoKey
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
        navigator.navigate(ChatInfoKey)
        navigator.navigate(TagManagementKey)
        navigator.navigate(SearchKey(initialTagId = "work"))

        assertEquals(listOf(TimelineKey, ChatInfoKey, TagManagementKey, SearchKey("work")), stack.toList())
    }

    @Test
    fun popBackRemovesOnlyTheTopEntry() {
        navigator.navigate(ChatInfoKey)
        navigator.navigate(SearchKey())

        navigator.popBack()

        assertEquals(listOf(TimelineKey, ChatInfoKey), stack.toList())
    }

    @Test
    fun popToRootClearsAllIntermediateEntries() {
        navigator.navigate(ChatInfoKey)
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

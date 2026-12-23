package com.lazynotes.android.feature.search

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lazynotes.android.ui.format.NoteTimeFormatter
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.search.SearchPreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectingResultForwardsItsIdOnce() {
        val state = SearchPreviewFixtures.populated()
        val target = state.results.first()
        val selections = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                SearchScreen(NoteTimeFormatter(), state, onSelectNote = { selections += it })
            }
        }
        compose.onNodeWithText(target.body).performClick()
        compose.runOnIdle { assertEquals(listOf(target.id), selections) }
    }
}

package com.lazynotes.android.feature.search

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.lazynotes.android.ui.format.NoteTimeFormatter
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.search.SearchPreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun clearingKeepsFocusAndSearchOnlyDismissesKeyboard() {
        val updates = mutableListOf<String>()
        val state = SearchPreviewFixtures.populated()
        compose.setContent {
            LazyNotesTheme {
                SearchScreen(
                    NoteTimeFormatter(),
                    state,
                    SearchActions(onUpdateKeyword = { updates += it })
                )
            }
        }
        val field = compose.onNodeWithContentDescription("搜索输入框")
        field.performClick().assertIsFocused()
        compose.onNodeWithText("清除").performTouchInput { click() }
        field.assertIsFocused().performImeAction()
        field.assertIsNotFocused()
        compose.runOnIdle { assertEquals(listOf(""), updates) }
    }

    @Test
    fun tappingEmptyResultsDismissesKeyboard() {
        val state = SearchPreviewFixtures.empty()
        compose.setContent { LazyNotesTheme { SearchScreen(NoteTimeFormatter(), state) } }
        val field = compose.onNodeWithContentDescription("搜索输入框")
        field.performClick().assertIsFocused()
        // 空态没有列表可以拖动，点非交互文案也应结束输入。
        compose.onNodeWithText("没有找到相关笔记").performTouchInput { click() }
        field.assertIsNotFocused()
    }

    @Test
    fun filtersResetAndResultDragDismissKeyboard() {
        val state = SearchPreviewFixtures.populated()
        compose.setContent { LazyNotesTheme { SearchScreen(NoteTimeFormatter(), state) } }
        val field = compose.onNodeWithContentDescription("搜索输入框")
        for (label in listOf("今天", "未分类", "重置")) {
            field.performClick().assertIsFocused()
            compose.onNodeWithText(label).performClick()
            field.assertIsNotFocused()
        }
        field.performClick().assertIsFocused()
        compose.onNodeWithText(state.results.first().body).performTouchInput { swipeUp() }
        field.assertIsNotFocused()
    }

    @Test
    fun selectingResultForwardsItsIdOnce() {
        val state = SearchPreviewFixtures.populated()
        val target = state.results.first()
        val selections = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                SearchScreen(
                    NoteTimeFormatter(),
                    state,
                    SearchActions(onSelectNote = { selections += it })
                )
            }
        }
        compose.onNodeWithText(target.body).performClick()
        compose.runOnIdle { assertEquals(listOf(target.id), selections) }
    }
}

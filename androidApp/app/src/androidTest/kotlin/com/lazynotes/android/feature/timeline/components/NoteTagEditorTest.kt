package com.lazynotes.android.feature.timeline.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.tags.TagPreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NoteTagEditorTest {
    @get:Rule val compose = createComposeRule()

    private fun show(onAdd: (String) -> Boolean): StateRestorationTester {
        val restoration = StateRestorationTester(compose)
        val state = TagPreviewFixtures.editorEmpty()
        restoration.setContent {
            LazyNotesTheme {
                NoteTagEditor(
                    state = state,
                    onToggleTag = {},
                    onAddNewTag = onAdd,
                    onRemoveNewTag = {},
                    onSave = {},
                    onRetryRead = {},
                    onDismiss = {},
                )
            }
        }
        return restoration
    }

    @Test
    fun rejectedInputIsKeptUntilAccepted() {
        val attempts = mutableListOf<String>()
        show {
            attempts += it
            attempts.size == 2
        }
        val input = compose.onNode(hasSetTextAction())
        input.performTextInput("户外")
        compose.onNodeWithText("添加").performClick()
        input.assertTextEquals("户外")
        compose.onNodeWithText("添加").performClick()
        // 清空后占位符也在合并语义中，只检查可编辑内容。
        input.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.runOnIdle { assertEquals(listOf("户外", "户外"), attempts) }
    }

    @Test
    fun unsubmittedNameSurvivesStateRestoration() {
        val restoration = show { error("恢复状态不应提交标签") }
        compose.onNode(hasSetTextAction()).performTextInput("待整理")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertTextEquals("待整理")
    }
}

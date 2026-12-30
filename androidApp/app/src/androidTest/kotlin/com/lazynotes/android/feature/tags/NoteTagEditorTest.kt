package com.lazynotes.android.feature.tags

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
    @get:Rule
    val compose = createComposeRule()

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
        input.assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.EditableText,
                AnnotatedString("")
            )
        )
        compose.runOnIdle { assertEquals(listOf("户外", "户外"), attempts) }
    }

    @Test
    fun unsubmittedNameSurvivesStateRestoration() {
        val restoration = show { error("恢复状态不应提交标签") }
        compose.onNode(hasSetTextAction()).performTextInput("待整理")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertTextEquals("待整理")
    }

    // L01：标签面板超过 9 个时展示红色超限提示、保留第 10 个标签可见并禁用保存。
    @Test
    fun overLimitShowsTenthTagAndDisablesSave() {
        var saves = 0
        compose.setContent {
            LazyNotesTheme {
                NoteTagEditor(
                    state = TagPreviewFixtures.editorOverLimit(),
                    onToggleTag = {},
                    onAddNewTag = { true },
                    onRemoveNewTag = {},
                    onSave = { saves++ },
                    onRetryRead = {},
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("已选标签 10/9，请移除多余标签").assertExists()
        compose.onNodeWithContentDescription("移除待新建标签 标签10").assertExists()
        compose.onNodeWithText("保存").assertIsNotEnabled()
        compose.onNodeWithText("保存").performClick()
        compose.runOnIdle { assertEquals(0, saves) }
    }
}

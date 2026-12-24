package com.lazynotes.android.feature.timeline

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.timeline.TimelinePreviewFixtures
import com.lazynotes.shared.timeline.TimelineState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TimelineScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun show(state: TimelineState, actions: TimelineActions) {
        compose.setContent {
            LazyNotesTheme {
                TimelineScreen(rememberTextFieldState(), state, actions, remember { FocusRequester() })
            }
        }
    }

    @Test
    fun typingThenSendingSubmitsOnce() {
        var submits = 0
        show(TimelinePreviewFixtures.empty(), TimelineActions(onSubmitNote = { submits++ }))
        compose.onNodeWithText("发送").assertDoesNotExist()
        compose.onNodeWithContentDescription("笔记输入框").performTextInput("周末计划")
        compose.onNodeWithText("发送").performClick()
        compose.runOnIdle { assertEquals(1, submits) }
    }

    @Test
    fun editingRoutesCancelAndSaveSeparately() {
        val events = mutableListOf<String>()
        show(
            TimelinePreviewFixtures.editing(),
            TimelineActions(onCancelEdit = { events += "取消" }, onSubmitNote = { events += "保存" }),
        )
        compose.onNodeWithContentDescription("笔记输入框").performTextInput("更新计划")
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("保存").performClick()
        compose.runOnIdle { assertEquals(listOf("取消", "保存"), events) }
    }

    @Test
    fun retryTargetsFailedRowOnly() {
        val retries = mutableListOf<String>()
        val state = TimelinePreviewFixtures.savingAndFailed()
        show(state, TimelineActions(onRetrySave = { retries += it }))
        compose.onNodeWithContentDescription("保存失败，点击重试").performClick()
        compose.runOnIdle { assertEquals(listOf("failed"), retries) }
    }

    @Test
    fun discardDialogRoutesCancelAndConfirmSeparately() {
        val events = mutableListOf<String>()
        show(
            TimelinePreviewFixtures.discardConfirmation(),
            TimelineActions(
                onDismissDiscardConfirmation = { events += "取消" },
                onConfirmDiscardDraft = { events += "继续" },
            ),
        )
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("继续编辑").performClick()
        compose.runOnIdle { assertEquals(listOf("取消", "继续"), events) }
    }
}

package com.lazynotes.android.feature.timeline

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
    @get:Rule
    val compose = createComposeRule()

    private fun show(
        state: TimelineState,
        actions: TimelineActions,
        input: TextFieldState? = null,
    ) {
        compose.setContent {
            LazyNotesTheme {
                TimelineScreen(
                    remember(input) { TimelineDraft(input ?: TextFieldState()) },
                    state,
                    actions,
                    remember { FocusRequester() },
                )
            }
        }
    }

    // 复用同一草稿切换模式，回填与清空也应立即更新派生反馈。
    @Test
    fun draftFeedbackFollowsModeAndReplacement() {
        val draft = TimelineDraft()
        draft.replace("#工作")
        assertEquals(true, draft.feedback(isEditing = false).tagsOnly)
        assertEquals(true, draft.feedback(isEditing = true).canSubmit)
        assertEquals(true, draft.feedback(isEditing = false).tagsOnly)
        draft.replace("")
        assertEquals(false, draft.feedback(isEditing = false).showSubmit)
        assertEquals(false, draft.feedback(isEditing = true).canSubmit)
    }

    // 同一份时间线快照下，账号标题变化和退出都只更新顶栏。
    @Test
    fun titleFollowsAccountWithoutChangingTimelineState() {
        val state = TimelinePreviewFixtures.empty()
        val title = mutableStateOf<String?>(null)
        compose.setContent {
            LazyNotesTheme {
                TimelineScreen(
                    remember { TimelineDraft() },
                    state,
                    TimelineActions(),
                    remember { FocusRequester() },
                    title = title.value,
                )
            }
        }
        compose.onNodeWithText("懒人笔记").assertExists()
        compose.runOnIdle { title.value = "小满" }
        compose.onNodeWithText("小满").assertExists()
        compose.runOnIdle { title.value = null }
        compose.onNodeWithText("懒人笔记").assertExists()
    }

    @Test
    fun clickingBubbleAvatarOpensProfile() {
        var profileOpens = 0
        show(
            TimelinePreviewFixtures.populated(),
            TimelineActions(onOpenProfile = { profileOpens++ }),
        )
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("个人主页"))[0].performClick()
        compose.runOnIdle { assertEquals(1, profileOpens) }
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
            TimelineActions(
                onCancelEdit = { events += "取消" },
                onSubmitNote = { events += "保存" }
            ),
        )
        compose.onNodeWithContentDescription("笔记输入框").performTextInput("更新计划")
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("保存").performClick()
        compose.runOnIdle { assertEquals(listOf("取消", "保存"), events) }
    }

    @Test
    fun localAndCloudFailuresUseSeparateRetryActions() {
        val saveRetries = mutableListOf<String>()
        var syncRetries = 0
        val state = TimelinePreviewFixtures.savingAndFailed()
        show(
            state,
            TimelineActions(
                onRetrySave = { saveRetries += it },
                onRetrySync = { syncRetries++ },
            )
        )
        compose.onNodeWithContentDescription("保存失败，点击重试").performClick()
        compose.runOnIdle {
            assertEquals(listOf("failed"), saveRetries)
            assertEquals(0, syncRetries)
        }
        compose.onNodeWithContentDescription("同步失败，点击重试").performClick()
        compose.runOnIdle {
            assertEquals(listOf("failed"), saveRetries)
            assertEquals(1, syncRetries)
        }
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

    // L01：999 汉字 + 家庭 Emoji 刚好 1,000 字不显示计数，追加 1 字拦截提交，删回后只提交一次。
    @Test
    fun bodyLimitBlocksOverLimitAndSubmitsOnceAfterTrimming() {
        var submits = 0
        val input = TextFieldState("汉".repeat(999) + "👨‍👩‍👧‍👦")
        show(TimelinePreviewFixtures.empty(), TimelineActions(onSubmitNote = { submits++ }), input)

        compose.onNodeWithText("超出", substring = true).assertDoesNotExist()
        compose.onNodeWithText("发送").assertIsEnabled()

        compose.runOnIdle { input.edit { append("超") } }
        compose.onNodeWithText("1001/1000 字，超出 1 字").assertExists()
        compose.onNodeWithText("发送").assertIsNotEnabled()
        compose.onNodeWithText("发送").performClick()
        compose.runOnIdle { assertEquals(0, submits) }

        compose.runOnIdle { input.edit { delete(length - 1, length) } }
        compose.onNodeWithText("超出", substring = true).assertDoesNotExist()
        compose.onNodeWithText("发送").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, submits) }
    }

    // L01：新建模式仅正文计数且标签未达上限时隐藏标签计数，同串文本在编辑模式下将 #标签 计入正文。
    @Test
    fun tagsExcludedFromBodyOnCreateButCountedOnEdit() {
        val text = "汉".repeat(1000) + " #标签"
        val input = TextFieldState(text)
        show(TimelinePreviewFixtures.empty(), TimelineActions(), input)
        compose.onNodeWithText("标签 ", substring = true).assertDoesNotExist()
        compose.onNodeWithText("超出", substring = true).assertDoesNotExist()
        compose.onNodeWithText("发送").assertIsEnabled()
    }

    // L01：编辑模式把 #标签 计入正文并触发超限禁用。
    @Test
    fun editModeCountsTagsAsBodyAndDisablesSave() {
        val input = TextFieldState("汉".repeat(1000) + " #标签")
        show(TimelinePreviewFixtures.editing(), TimelineActions(), input)
        compose.onNodeWithText("1004/1000 字，超出 4 字").assertExists()
        compose.onNodeWithText("保存").assertIsNotEnabled()
    }

    // L01：大小写重复标签去重，小于 9 个隐藏计数，9 个显示上限且可发送，第 10 个禁用，移除后恢复并隐藏。
    @Test
    fun composerTagLimitDeduplicatesCaseAndBlocksTenthTag() {
        val eightWithDup = (1..8).joinToString(" ") { "#T$it" } + " #t1"
        val input = TextFieldState("正文 $eightWithDup")
        show(TimelinePreviewFixtures.empty(), TimelineActions(), input)

        compose.onNodeWithText("标签 ", substring = true).assertDoesNotExist()
        compose.onNodeWithText("发送").assertIsEnabled()

        compose.runOnIdle { input.edit { append(" #T9") } }
        compose.onNodeWithText("标签 9/9").assertExists()
        compose.onNodeWithText("发送").assertIsEnabled()

        compose.runOnIdle { input.edit { append(" #十") } }
        compose.onNodeWithText("标签 10/9，请移除多余标签").assertExists()
        compose.onNodeWithText("发送").assertIsNotEnabled()

        compose.runOnIdle { input.edit { delete(length - 3, length) } }
        compose.onNodeWithText("标签 9/9").assertExists()
        compose.onNodeWithText("发送").assertIsEnabled()

        compose.runOnIdle { input.edit { delete(length - 4, length) } }
        compose.onNodeWithText("标签 ", substring = true).assertDoesNotExist()
        compose.onNodeWithText("发送").assertIsEnabled()
    }
}

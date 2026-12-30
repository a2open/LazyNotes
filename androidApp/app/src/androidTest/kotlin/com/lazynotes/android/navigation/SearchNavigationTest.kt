package com.lazynotes.android.navigation

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.lazynotes.android.feature.timeline.TimelineActions
import com.lazynotes.android.feature.timeline.components.TimelineList
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.TimelineState
import com.lazynotes.shared.timeline.createTimelineStore
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    private val keyword = UUID.randomUUID().toString()
    private val target = "定位目标 $keyword"
    private val latest = "占位 " + UUID.randomUUID() + "\n上下文".repeat(90)

    // 仅写入独立测试包。后发的长笔记占满首屏，避免目标原本可见导致定位用例误通过。
    private fun prepareLocation(tag: String? = null): TimelineState = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "com.lazynotes.android.uitest")
        withContext(Dispatchers.Main.immediate) {
            val store = createTimelineStore(context, this) {}
            try {
                withTimeout(15_000) {
                    store.state.first { it.canWrite }
                    for (body in listOf(target, latest)) {
                        // 新建时会从正文剥离标签，定位和保存断言仍使用原正文。
                        store.submit(if (body == target && tag != null) "$body #$tag" else body)
                        store.state.first { state ->
                            state.rows.any { it.body == body && it.saveStatus == SaveStatus.Saved }
                        }
                    }
                    store.locateNote(store.snapshot.rows.single { it.body == target }.id)
                    store.snapshot
                }
            } finally {
                store.close()
            }
        }
    }

    @Test
    fun locatingOffscreenRowAcknowledgesItsIdOnce() {
        val state = prepareLocation()
        val receipts = mutableListOf<String>()
        val actions = TimelineActions(onAcknowledgeScroll = { receipts += it })
        compose.setContent {
            LazyNotesTheme {
                TimelineList(
                    rows = state.rows,
                    editingId = null,
                    highlightedId = null,
                    canWrite = true,
                    listState = rememberLazyListState(),
                    scrollRequest = state.readyScrollRequest,
                    menuRowId = null,
                    onMenuChange = {},
                    actions = actions,
                )
            }
        }
        compose.onNodeWithText(target).assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(
                listOf(state.rows.single { it.body == target }.id),
                receipts
            )
        }
    }

    @Test
    fun selectingSearchResultFromProfileReturnsToLocatedNote() {
        prepareLocation()
        compose.setContent { LazyNotesTheme { LazyNotesApp() } }
        awaitText(latest)
        compose.onNodeWithText(target).assertIsNotDisplayed()
        compose.onNodeWithContentDescription("更多").performClick()
        compose.onNodeWithText("查看聊天记录").performClick()
        compose.onNodeWithContentDescription("搜索输入框").performTextInput(keyword)
        awaitText("1 条笔记")
        compose.onNodeWithText(target).performClick()
        compose.onNodeWithContentDescription("笔记输入框").assertIsDisplayed()
        compose.onNodeWithText(target).assertIsDisplayed()
    }

    @Test
    fun backFromTagSearchReturnsThroughManagementAndProfile() {
        openTagSearch()

        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("标签管理").assertIsDisplayed()
        compose.onNodeWithText("个人主页").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("个人主页").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("笔记输入框").assertIsDisplayed()
        compose.onNodeWithText(target).assertIsNotDisplayed()
    }

    @Test
    fun selectingTagSearchResultSkipsIntermediatePagesAndLocatesNote() {
        openTagSearch()

        compose.onNodeWithText(target).performClick()
        compose.onNodeWithContentDescription("笔记输入框").assertIsDisplayed()
        compose.onNodeWithText(target).assertIsDisplayed()
    }

    // 从个人主页经标签管理进入搜索，唯一标签应只命中首屏外的目标笔记。
    private fun openTagSearch() {
        val tag = "导航${keyword.take(8)}"
        prepareLocation(tag)
        compose.setContent { LazyNotesTheme { LazyNotesApp() } }
        awaitText(latest)
        compose.onNodeWithText(target).assertIsNotDisplayed()
        compose.onNodeWithContentDescription("更多").performClick()
        compose.onNodeWithText("标签管理").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("#$tag"))
        compose.onNodeWithText("#$tag").performClick()
        awaitText("1 条笔记")
        compose.onNodeWithText("全部标签（已选 1）").assertIsDisplayed()
        compose.onNodeWithText(target).assertIsDisplayed()
    }

    private fun awaitText(body: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText(body)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}

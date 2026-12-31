package com.lazynotes.android.feature.auth

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lazynotes.android.feature.auth.components.GuestMergeDialogCard
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.account.AuthPreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AuthScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun loginScreenRoutesSubmitAndSwitchMode() {
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                AuthScreen(
                    state = AuthPreviewFixtures.loginFilled(),
                    actions = AuthActions(
                        onSubmit = { events += "submit" },
                        onSwitchMode = { events += "switch" },
                    ),
                )
            }
        }
        compose.onNode(hasText("登录") and hasClickAction()).assertIsEnabled().performClick()
        compose.onNodeWithText("注册新账号").performClick()
        compose.runOnIdle { assertEquals(listOf("submit", "switch"), events) }
    }

    @Test
    fun registerScreenDisablesResendDuringCountdown() {
        compose.setContent {
            LazyNotesTheme {
                AuthScreen(state = AuthPreviewFixtures.registerCodeSent())
            }
        }
        compose.onNodeWithText("45s 后重发").assertIsNotEnabled()
        compose.onNodeWithText("完成注册").assertIsEnabled()
    }

    @Test
    fun registerScreenBlocksLongNickname() {
        compose.setContent {
            LazyNotesTheme {
                AuthScreen(state = AuthPreviewFixtures.registerNicknameTooLong())
            }
        }
        compose.onNodeWithText("创建账号").assertExists()
        compose.onNodeWithText("昵称最多 24 字").assertExists()
        compose.onNodeWithText("完成注册").assertIsNotEnabled()
    }

    @Test
    fun guestMergeDialogShowsEmailCountAndRoutesActions() {
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                GuestMergeDialogCard(
                    dialog = AuthPreviewFixtures.guestMergeConfirm(),
                    onDismiss = { events += "dismiss" },
                    onConfirm = { events += "confirm" },
                )
            }
        }
        compose.onNodeWithText("xiaoman@example.com", substring = true).assertExists()
        compose.onNodeWithText("20 条游客笔记", substring = true).assertExists()
        compose.onNodeWithText("暂不合并").assertIsEnabled().performClick()
        compose.onNodeWithText("合并").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("dismiss", "confirm"), events) }
    }
}

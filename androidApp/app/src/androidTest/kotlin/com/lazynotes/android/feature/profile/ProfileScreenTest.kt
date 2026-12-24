package com.lazynotes.android.feature.profile

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.profile.ProfilePreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileScreenTest {
    @get:Rule val compose = createComposeRule()

    // 02.4：游客态展示默认称呼「懒人」、本地统计与关于入口，不暴露已登录资料项。
    @Test
    fun guestModeDisplaysDefaultNameAndCounts() {
        var openedAbout = 0
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.guest(),
                    actions = ProfileActions(onOpenAbout = { openedAbout++ }),
                )
            }
        }
        compose.onNodeWithText("懒人").assertExists()
        compose.onNodeWithText("游客 · 仅在本机记录").assertExists()
        compose.onNodeWithText("3 条笔记").assertExists()
        compose.onNodeWithText("2 个标签").assertExists()
        compose.onNodeWithText("头像").assertDoesNotExist()
        compose.onNodeWithText("关于懒人笔记").performClick()
        compose.runOnIdle { assertEquals(1, openedAbout) }
    }

    @Test
    fun signedInWithoutSyncHandlerHidesSyncRow() {
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(state = ProfilePreviewFixtures.signedInNamed())
            }
        }
        compose.onNodeWithText("昵称").assertExists()
        compose.onNodeWithText("手动同步").assertDoesNotExist()
        compose.onNodeWithText("已同步").assertDoesNotExist()
    }

    // 02.4：已登录态路由头像更换、昵称编辑与手动同步事件；同步与头像失败时展示错误说明。
    @Test
    fun signedInRoutesProfileActionsAndShowsFailures() {
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.syncFailedWithAvatarError(),
                    actions = ProfileActions(
                        onPickAvatar = { events += "avatar" },
                        onOpenNicknameEditor = { events += "nickname" },
                        onRequestManualSync = { events += "sync" },
                    ),
                )
            }
        }
        compose.onNodeWithText("头像更新失败，已保留原头像").assertExists()
        compose.onNodeWithText("2 条失败").assertExists()
        compose.onNodeWithText("头像").performClick()
        compose.onNodeWithText("昵称").performClick()
        compose.onNodeWithText("重试同步").performClick()
        compose.runOnIdle { assertEquals(listOf("avatar", "nickname", "sync"), events) }
    }

    // 02.4：昵称编辑弹窗超限时展示提示并禁用保存。
    @Test
    fun nicknameDialogBlocksOversizedInput() {
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(state = ProfilePreviewFixtures.editingNicknameTooLong())
            }
        }
        compose.onNodeWithText("修改昵称").assertExists()
        compose.onNodeWithText("昵称最多 24 字").assertExists()
        compose.onNodeWithText("保存").assertIsNotEnabled()
    }

    // 02.4：昵称编辑弹窗合法输入时可点击保存。
    @Test
    fun nicknameDialogAllowsValidSave() {
        var saves = 0
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.editingNickname(),
                    actions = ProfileActions(onSaveNickname = { saves++ }),
                )
            }
        }
        compose.onNodeWithText("保存").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, saves) }
    }
}

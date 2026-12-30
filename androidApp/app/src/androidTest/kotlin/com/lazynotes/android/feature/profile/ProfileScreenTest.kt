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
    @get:Rule
    val compose = createComposeRule()

    // 02.4：游客态展示默认称呼「懒人」、本地统计、内容入口与设置入口，不直接暴露已登录资料与注销项。
    @Test
    fun guestModeDisplaysDefaultNameCountsContentEntriesAndSettings() {
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.guest(),
                    actions = ProfileActions(
                        onOpenSearch = { events += "search" },
                        onOpenTagManagement = { events += "tags" },
                        onOpenSettings = { events += "settings" },
                    ),
                )
            }
        }
        compose.onNodeWithText("懒人").assertExists()
        compose.onNodeWithText("游客 · 仅在本机记录").assertExists()
        compose.onNodeWithText("3 条笔记").assertExists()
        compose.onNodeWithText("2 个标签").assertExists()
        compose.onNodeWithText("头像").assertDoesNotExist()
        compose.onNodeWithText("注销账号").assertDoesNotExist()
        compose.onNodeWithText("登录/注册").assertDoesNotExist()
        compose.onNodeWithText("查看聊天记录").performClick()
        compose.onNodeWithText("标签管理").performClick()
        compose.onNodeWithText("设置").performClick()
        compose.runOnIdle { assertEquals(listOf("search", "tags", "settings"), events) }
    }

    // 游客态已配置云端时展示合并后的单一「登录/注册」入口。
    @Test
    fun guestModeRoutesUnifiedLoginRegisterActionWhenConfigured() {
        var authOpened = 0
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.guest(),
                    actions = ProfileActions(onOpenAuth = { authOpened++ }),
                )
            }
        }
        compose.onNodeWithText("登录/注册").performClick()
        compose.onNodeWithText("注册新账号").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, authOpened) }
    }

    // 已登录态点击顶部身份卡进入个人信息页，不直接平铺退出与注销。
    @Test
    fun signedInRoutesHeaderToProfileInfoAndHidesDirectAccountExit() {
        var openedInfo = 0
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.signedInNamed(),
                    actions = ProfileActions(onOpenProfileInfo = { openedInfo++ }),
                )
            }
        }
        compose.onNodeWithText("小满").performClick()
        compose.onNodeWithText("手动同步").assertDoesNotExist()
        compose.onNodeWithText("退出登录").assertDoesNotExist()
        compose.onNodeWithText("注销账号").assertDoesNotExist()
        compose.onNodeWithText("设置").assertExists()
        compose.runOnIdle { assertEquals(1, openedInfo) }
    }

    // 同步失败时个人主页展示重试同步入口与状态提示。
    @Test
    fun signedInRoutesSyncRetry() {
        var syncs = 0
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.syncFailedWithAvatarError(),
                    actions = ProfileActions(onRequestManualSync = { syncs++ }),
                )
            }
        }
        compose.onNodeWithText("同步失败").assertExists()
        compose.onNodeWithText("重试同步").performClick()
        compose.runOnIdle { assertEquals(1, syncs) }
    }

    // 02.4：个人信息页集中承载头像、昵称与只读邮箱，并展示头像上传失败说明。
    @Test
    fun profileInfoRoutesAvatarAndNicknameAndShowsAvatarFailure() {
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                ProfileInfoScreen(
                    state = ProfilePreviewFixtures.syncFailedWithAvatarError(),
                    actions = ProfileInfoActions(
                        onPickAvatar = { events += "avatar" },
                        onOpenNicknameEditor = { events += "nickname" },
                    ),
                )
            }
        }
        compose.onNodeWithText("头像更新失败，已保留原头像").assertExists()
        compose.onNodeWithText("xiaoman@example.com").assertExists()
        compose.onNodeWithText("头像").performClick()
        compose.onNodeWithText("昵称").performClick()
        compose.runOnIdle { assertEquals(listOf("avatar", "nickname"), events) }
    }

    // 离线态个人信息页可读但禁用编辑并给出离线原因提示。
    @Test
    fun profileInfoOfflineDisablesEditingWithReason() {
        compose.setContent {
            LazyNotesTheme {
                ProfileInfoScreen(state = ProfilePreviewFixtures.offlineSignedIn())
            }
        }
        compose.onNodeWithText("xiaoman@example.com").assertExists()
        compose.onNodeWithText("当前离线，恢复网络后可修改资料").assertExists()
        compose.onNodeWithText("头像").assertIsNotEnabled()
        compose.onNodeWithText("昵称").assertIsNotEnabled()
    }

    // 02.4：昵称编辑弹窗超限时展示提示并禁用保存。
    @Test
    fun nicknameDialogBlocksOversizedInput() {
        compose.setContent {
            LazyNotesTheme {
                ProfileInfoScreen(state = ProfilePreviewFixtures.editingNicknameTooLong())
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
                ProfileInfoScreen(
                    state = ProfilePreviewFixtures.editingNickname(),
                    actions = ProfileInfoActions(onSaveNickname = { saves++ }),
                )
            }
        }
        compose.onNodeWithText("保存").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, saves) }
    }

    // 02.5：注销清理中断后在个人主页保留「继续清理注销账号」与续跑弹层。
    @Test
    fun postponedCleanupRemainsAvailableAfterSignOut() {
        var resumed = 0
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.deletionPostponed(),
                    actions = ProfileActions(onRequestDeleteAccount = { resumed++ }),
                )
            }
        }
        compose.onNodeWithText("继续清理注销账号").performClick()
        compose.runOnIdle { assertEquals(1, resumed) }
    }

    @Test
    fun reauthenticationRequiredShowsAndRoutesRelogin() {
        var relogins = 0
        compose.setContent {
            LazyNotesTheme {
                ProfileScreen(
                    state = ProfilePreviewFixtures.reauthenticationRequired(),
                    actions = ProfileActions(onOpenAuth = { relogins++ }),
                )
            }
        }
        compose.onNodeWithText("重新登录").performClick()
        compose.runOnIdle { assertEquals(1, relogins) }
    }
}

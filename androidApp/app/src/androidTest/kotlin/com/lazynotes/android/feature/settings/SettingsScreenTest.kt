package com.lazynotes.android.feature.settings

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.shared.profile.ProfilePreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun changePasswordActionDoesNotStartDeletion() {
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                AccountSecurityScreen(
                    email = "test@example.com",
                    actions = AccountSecurityActions(
                        onOpenChangePassword = { events += "password" },
                        onRequestDeleteAccount = { events += "delete" },
                    ),
                )
            }
        }
        compose.onNodeWithText("修改密码").performClick()
        assertEquals(listOf("password"), events)
    }

    // 游客态设置页仅展示关于入口及版本号，隐藏账号与安全和退出登录。
    @Test
    fun guestSettingsShowsOnlyAboutWithVersion() {
        var aboutClicks = 0
        compose.setContent {
            LazyNotesTheme {
                SettingsScreen(
                    signedIn = false,
                    actions = SettingsActions(onOpenAbout = { aboutClicks++ }),
                    versionName = "0.2.0",
                )
            }
        }
        compose.onNodeWithText("账号与安全").assertDoesNotExist()
        compose.onNodeWithText("退出登录").assertDoesNotExist()
        compose.onNodeWithText("v0.2.0").assertExists()
        compose.onNodeWithText("关于懒人笔记").performClick()
        compose.runOnIdle { assertEquals(1, aboutClicks) }
    }

    // 已登录态设置页路由账号与安全、关于及退出登录动作。
    @Test
    fun signedInSettingsRoutesSecurityAboutAndSignOut() {
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                SettingsScreen(
                    signedIn = true,
                    actions = SettingsActions(
                        onOpenAccountSecurity = { events += "security" },
                        onOpenAbout = { events += "about" },
                        onRequestSignOut = { events += "signout" },
                    ),
                    versionName = "0.2.0",
                )
            }
        }
        compose.onNodeWithText("账号与安全").performClick()
        compose.onNodeWithText("关于懒人笔记").performClick()
        compose.onNodeWithText("退出登录").performClick()
        compose.runOnIdle { assertEquals(listOf("security", "about", "signout"), events) }
    }

    // 02.5：设置页退出登录弹窗区分取消与确认，并展示保留云端与未同步数据说明。
    @Test
    fun signOutDialogRoutesCancelAndConfirmSeparately() {
        val events = mutableListOf<String>()
        val dialog = ProfilePreviewFixtures.confirmingSignOut().signOutDialog
        compose.setContent {
            LazyNotesTheme {
                SettingsScreen(
                    signedIn = true,
                    signOutDialog = dialog,
                    actions = SettingsActions(
                        onDismissSignOutDialog = { events += "cancel" },
                        onConfirmSignOut = { events += "confirm" },
                    ),
                )
            }
        }
        compose.onNodeWithText("不会删除云端账号与数据", substring = true).assertExists()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("退出").performClick()
        compose.runOnIdle { assertEquals(listOf("cancel", "confirm"), events) }
    }

    // 02.5：账号与安全页展示只读邮箱与注销入口，点击后进入影响说明与发码流程。
    @Test
    fun accountSecurityDisplaysEmailAndRoutesDeleteAccountFlow() {
        val events = mutableListOf<String>()
        val state = ProfilePreviewFixtures.deleteAccountImpact()
        compose.setContent {
            LazyNotesTheme {
                AccountSecurityScreen(
                    email = state.identity.email.orEmpty(),
                    deleteAccountDialog = state.deleteAccountDialog,
                    actions = AccountSecurityActions(
                        onRequestDeleteAccount = { events += "delete" },
                        onSendDeleteCode = { events += "send" },
                    ),
                )
            }
        }
        compose.onNodeWithText("登录邮箱").assertExists()
        compose.onNodeWithText("xiaoman@example.com").assertExists()
        compose.onNodeWithText("修改密码").assertDoesNotExist()
        compose.onNodeWithText("永久删除", substring = true).assertExists()
        compose.onNodeWithText("发送验证码").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("send"), events) }
    }

    // 02.5：注销验证码过期时保留重发入口与错误说明。
    @Test
    fun deleteAccountExpiredShowsResendAndError() {
        var resends = 0
        val state = ProfilePreviewFixtures.deleteAccountCodeExpired()
        compose.setContent {
            LazyNotesTheme {
                AccountSecurityScreen(
                    email = state.identity.email.orEmpty(),
                    deleteAccountDialog = state.deleteAccountDialog,
                    actions = AccountSecurityActions(onSendDeleteCode = { resends++ }),
                )
            }
        }
        compose.onNodeWithText("验证码已过期", substring = true).assertExists()
        compose.onNodeWithText("重发").performClick()
        compose.runOnIdle { assertEquals(1, resends) }
    }

    // 02.5：注销清理中断后展示断点重试按钮并回调确认续跑。
    @Test
    fun deleteAccountCleanupInterruptedRoutesRetry() {
        var retries = 0
        val state = ProfilePreviewFixtures.deleteAccountCleanupInterrupted()
        compose.setContent {
            LazyNotesTheme {
                AccountSecurityScreen(
                    email = state.identity.email.orEmpty(),
                    deleteAccountDialog = state.deleteAccountDialog,
                    actions = AccountSecurityActions(onConfirmDeleteAccount = { retries++ }),
                )
            }
        }
        compose.onNodeWithText("云端清理中断", substring = true).assertExists()
        compose.onNodeWithText("取消").assertDoesNotExist()
        compose.onNodeWithText("稍后处理").assertIsEnabled()
        compose.onNodeWithText("重试清理").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }
}

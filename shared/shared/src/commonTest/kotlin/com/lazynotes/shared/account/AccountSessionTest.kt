package com.lazynotes.shared.account

import com.lazynotes.shared.profile.RemoteAvatar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountSessionTest {
    private val session = AccountSession()

    @Test
    fun restoredAccountCannotSyncUntilVerified() {
        assertNull(session.state.value)
        val scope = session.start("a")
        assertEquals(AccountAccess.Pending, session.state.value?.access)
        session.onAccessChecked(scope, AccountAccess.Active, "a")
        session.publishNickname(scope, " 小满 ")
        session.onAccessChecked(scope, AccountAccess.Pending)
        assertEquals(AccountState(scope, AccountAccess.Pending, "小满"), session.state.value)
        session.signOut(scope)
        session.onAccessChecked(scope, AccountAccess.Active, "a")
        assertNull(session.state.value)
    }

    @Test
    fun mismatchedIdentityNeverOpensLocalAccount() {
        val scope = session.start("a")
        session.onAccessChecked(scope, AccountAccess.Active, "b")
        assertEquals(AccountAccess.ReauthenticationRequired, session.state.value?.access)
    }

    @Test
    fun deniedSessionCannotBeRevivedByLateSuccess() {
        val scope = session.start("a")
        session.onAccessChecked(scope, AccountAccess.Active, "a")
        session.publishNickname(scope, "旧昵称")
        session.onAccessChecked(scope, AccountAccess.ReauthenticationRequired)
        session.onAccessChecked(scope, AccountAccess.Active, "a")
        session.publishNickname(scope, "迟到")
        assertEquals(
            AccountState(scope, AccountAccess.ReauthenticationRequired),
            session.state.value
        )
    }

    @Test
    fun reLoginAndAccountSwitchIgnorePreviousRequests() {
        val old = session.start("a")
        for (id in listOf("a", "b")) {
            val current = session.start(id)
            session.onAccessChecked(current, AccountAccess.Active, id)
            session.publishNickname(old, "迟到")
            session.onAccessChecked(old, AccountAccess.ReauthenticationRequired)
            session.signOut(old)
            assertEquals(AccountState(current, AccountAccess.Active), session.state.value)
        }
    }

    @Test
    fun applyRemoteProfileMergesFieldsByRevisionAndPreservesAvatarWhenUnavailable() {
        val scope = session.start("a")
        session.onAccessChecked(scope, AccountAccess.Active, "a")
        val baseline = checkNotNull(session.captureProfileBaseline(scope))

        // 仅修改昵称后，迟到的远端回读不得覆盖新昵称，但应正常应用远端头像。
        assertTrue(session.publishNickname(scope, "新昵称"))
        val merged = session.applyRemoteProfile(
            baseline,
            "旧昵称",
            RemoteAvatar.Ready("https://cos.example/a.jpg?sign=1"),
        )
        assertTrue(merged.applied)
        assertNull(merged.replacedAvatarPath)
        assertEquals("新昵称", session.state.value?.nickname)
        assertEquals("https://cos.example/a.jpg?sign=1", session.state.value?.avatarUrl)

        // 头像拉取不可用时保留现有头像；且版本已过期的全丢弃应返回 applied = false。
        val nextBaseline = checkNotNull(session.captureProfileBaseline(scope))
        val unavailable =
            session.applyRemoteProfile(nextBaseline, "新昵称", RemoteAvatar.Unavailable)
        assertFalse(unavailable.applied)
        assertEquals("https://cos.example/a.jpg?sign=1", session.state.value?.avatarUrl)

        // 远端换头像时更新 URL，并返回被替换的旧地址供调用方按需清理临时文件。
        val replaced = session.applyRemoteProfile(
            nextBaseline,
            "远端昵称",
            RemoteAvatar.Ready("https://cos.example/b.jpg?sign=2"),
        )
        assertTrue(replaced.applied)
        assertEquals("https://cos.example/a.jpg?sign=1", replaced.replacedAvatarPath)
        assertEquals("远端昵称", session.state.value?.nickname)
        assertEquals("https://cos.example/b.jpg?sign=2", session.state.value?.avatarUrl)
    }
}

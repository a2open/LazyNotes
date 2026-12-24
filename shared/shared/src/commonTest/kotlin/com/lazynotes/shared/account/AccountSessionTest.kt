package com.lazynotes.shared.account

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
        assertEquals(AccountState(scope, AccountAccess.ReauthenticationRequired), session.state.value)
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
}

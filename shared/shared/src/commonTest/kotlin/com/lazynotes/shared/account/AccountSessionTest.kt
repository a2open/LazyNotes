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
        session.onAccessChecked(scope, "ACTIVE", "a")
        session.onProfileLoaded(scope, " 小满 ")
        session.onAccessChecked(scope, "UNAVAILABLE")
        assertEquals(AccountState(scope, AccountAccess.Pending, "小满"), session.state.value)
        session.signOut(scope)
        session.onAccessChecked(scope, "ACTIVE", "a")
        assertNull(session.state.value)
    }

    @Test
    fun mismatchedIdentityNeverOpensLocalAccount() {
        val scope = session.start("a")
        session.onAccessChecked(scope, "ACTIVE", "b")
        assertEquals(AccountAccess.ReauthenticationRequired, session.state.value?.access)
    }

    @Test
    fun deniedSessionCannotBeRevivedByLateSuccess() {
        val scope = session.start("a")
        session.onAccessChecked(scope, "ACTIVE", "a")
        session.onProfileLoaded(scope, "旧昵称")
        session.onAccessChecked(scope, "REAUTHENTICATE")
        session.onAccessChecked(scope, "ACTIVE", "a")
        session.onProfileLoaded(scope, "迟到")
        assertEquals(AccountState(scope, AccountAccess.ReauthenticationRequired), session.state.value)
    }

    @Test
    fun reLoginAndAccountSwitchIgnorePreviousRequests() {
        val old = session.start("a")
        for (id in listOf("a", "b")) {
            val current = session.start(id)
            session.onAccessChecked(current, "ACTIVE", id)
            session.onProfileLoaded(old, "迟到")
            session.onAccessChecked(old, "REAUTHENTICATE")
            session.signOut(old)
            assertEquals(AccountState(current, AccountAccess.Active), session.state.value)
        }
    }
}

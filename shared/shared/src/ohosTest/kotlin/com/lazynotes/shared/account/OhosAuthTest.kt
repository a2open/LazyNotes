package com.lazynotes.shared.account

import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.noteSpace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 验证鸿蒙订阅边界，认证服务只使用可控制的内存替身。 */
class OhosAuthTest {
    @Test
    fun navigationStaysGuestUntilAccessIsVerified() {
        val parent = CoroutineScope(Dispatchers.Unconfined)
        val access = CompletableDeferred<String>()
        val vault = ProcessSessionVault()
        var logins = 0
        val api = object : AuthApi {
            override suspend fun login(email: String, password: String): AuthTokens {
                logins++
                return AuthTokens("test-id", "access", "refresh", 3600)
            }

            override suspend fun refresh(refreshToken: String): AuthTokens = error("无冷启动凭据")
            override suspend fun verifyAccess(tokens: AuthTokens) = access.await()
        }
        val account = AccountStore(parent, api, vault, Dispatchers.Unconfined)
        val store = AuthStore(parent, account)
        try {
            val states = mutableListOf<AuthState>()
            val subscription = observeAuth(store) { states += it }
            assertFalse(states.single().canSubmit)
            store.updateEmail("tester@example.com")
            store.updatePassword("Example123")
            assertTrue(states.last().canSubmit)
            store.submit()
            store.submit()
            assertEquals(1, logins)
            assertTrue(states.last().submitting)
            assertEquals(NoteSpace.Guest, account.state.value.noteSpace())
            assertNull(account.navigation.value.sessionKey)
            assertNull(vault.read())

            // 等待核验时切后台，账号会话仍应完成；恢复时仅交付最新快照。
            subscription.cancel()
            access.complete("tester@example.com")
            assertTrue(states.last().submitting)
            assertEquals(NoteSpace.Account("test-id"), account.state.value.noteSpace())
            assertEquals("test-id", vault.readSession()?.userId)
            assertEquals(account.state.value?.sessionKey, account.navigation.value.sessionKey)
            states.clear()
            observeAuth(store) { states += it }
            assertFalse(states.single().submitting)
            store.close()
            store.updatePassword("ignored")
            assertEquals(1, states.size)
        } finally {
            parent.cancel()
        }
    }

    @Test
    fun unconfiguredBuildDoesNotEnableSubmission() {
        val parent = CoroutineScope(Dispatchers.Unconfined)
        try {
            val account = buildAccountStore(parent, "", ProcessSessionVault()) {
                error("游客不应初始化网络引擎")
            }
            val store = AuthStore(parent, account)
            assertTrue(account.isSessionReady)
            assertFalse(account.isConfigured)
            store.updateEmail("tester@example.com")
            store.updatePassword("Example123")
            assertFalse(store.snapshot.canSubmit)
            store.switchMode()
            assertFalse(store.snapshot.canSendCode)
        } finally {
            parent.cancel()
        }
    }
}

private class ProcessSessionVault : SessionVault {
    private var session: String? = null

    override fun read(): String? = session

    override fun write(value: String) {
        session = value
    }

    override fun clear() {
        session = null
    }
}

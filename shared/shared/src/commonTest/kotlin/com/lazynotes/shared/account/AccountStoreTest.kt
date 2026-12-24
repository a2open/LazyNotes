package com.lazynotes.shared.account

import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class AccountStoreTest {
    private class MemoryVault : SessionVault {
        var markerFails = false
        override var clearPending = false
            set(value) {
                check(!markerFails)
                field = value
            }
        var value: String? = null
        var locked = false
        var writeFails = false
        var beforeWrite: () -> Unit = {}
        override fun read(): String? {
            check(!locked)
            return value
        }
        override fun write(value: String) {
            beforeWrite()
            check(!writeFails)
            this.value = value
        }
        override fun clear() {
            check(!locked)
            value = null
        }
    }

    private val vault = MemoryVault()
    private val first = Tokens("a", "first-access", "first-refresh", 120)
    private var next = Tokens("a", "next-access", "next-refresh", 120)
    private val refreshes = mutableListOf<String>()
    private var verify: suspend () -> Unit = {}
    private var signIn: () -> Tokens = { first }
    private val api = object : AuthApi {
        override suspend fun login(email: String, password: String) = signIn()
        override suspend fun refresh(refreshToken: String): Tokens {
            refreshes += refreshToken
            return next
        }
        override suspend fun verify(tokens: Tokens) = verify()
    }

    private fun TestScope.open(api: AuthApi? = this@AccountStoreTest.api): AccountStore =
        AccountStore(backgroundScope, api, vault, StandardTestDispatcher(testScheduler)).also { runCurrent() }

    @Test
    fun deniedCurrentIdentityStopsRenewalAndRequiresLogin() = runTest {
        vault.save(first)
        val store = open()
        verify = { throw AuthRejected() }
        store.login("a@example.invalid", "fake")
        runCurrent()
        assertEquals(AccountOperation.Rejected, store.operation.value)
        assertEquals(AccountAccess.ReauthenticationRequired, store.state.value?.access)
        assertNull(vault.value)
        advanceTimeBy(120_000)
        assertEquals(listOf(first.refresh), refreshes)
        verify = {}
        store.login("a@example.invalid", "fake")
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        store.close()
    }

    @Test
    fun wrongPasswordAndDeniedOtherAccountLeaveCurrentSessionIntact() = runTest {
        vault.save(first)
        val store = open()
        val original = store.state.value
        signIn = { throw AuthRejected() }
        store.login("a@example.invalid", "wrong")
        runCurrent()
        assertSame(original, store.state.value)
        signIn = { Tokens("b", "other", "other-refresh", 120) }
        verify = { throw AuthRejected() }
        store.login("b@example.invalid", "fake")
        runCurrent()
        assertSame(original, store.state.value)
        assertEquals(next.refresh, vault.restore()?.refresh)
        verify = {}
        advanceTimeBy(61_000)
        assertEquals(listOf(first.refresh, next.refresh), refreshes)
        store.close()
    }

    @Test
    fun failedSignOutRetriesDeletionEvenAfterRestart() = runTest {
        for (restart in listOf(false, true)) {
            vault.save(first)
            var store = open()
            vault.locked = true
            store.signOut()
            runCurrent()
            assertEquals(AccountOperation.StorageError, store.operation.value)
            assertNull(store.state.value)
            assertNotNull(vault.value)
            refreshes.clear()
            vault.locked = false
            if (restart) {
                store.close()
                store = open()
            } else {
                store.refresh()
                runCurrent()
            }
            assertEquals(AccountOperation.Idle, store.operation.value)
            assertNull(store.state.value)
            assertNull(vault.value)
            assertTrue(refreshes.isEmpty())
            store.close()
        }
    }

    @Test
    fun markerFailureStillAttemptsDeletionAndBlocksRecoveryInMemory() = runTest {
        vault.save(first)
        val store = open()
        vault.markerFails = true
        store.signOut()
        runCurrent()
        assertNull(vault.value)
        assertEquals(AccountOperation.StorageError, store.operation.value)
        // 标记与删除均失败时，进程内重试也只能清理。
        vault.save(first)
        vault.locked = true
        store.signOut()
        runCurrent()
        assertNotNull(vault.value)
        vault.locked = false
        vault.markerFails = false
        store.refresh()
        runCurrent()
        assertNull(store.state.value)
        assertNull(vault.value)
        assertEquals(listOf(first.refresh), refreshes)
        store.close()
    }

    @Test
    fun signOutDuringWriteClearsTheCompletedWrite() = runTest {
        val store = open()
        // 测试调度器在同一线程执行存储回调，模拟写入已开始且无法取消。
        vault.beforeWrite = store::signOut
        store.login("a@example.invalid", "fake")
        runCurrent()
        assertEquals(AccountOperation.Idle, store.operation.value)
        assertNull(store.state.value)
        assertNull(vault.value)
        store.close()
    }

    @Test
    fun failedRotationWritePausesAccessBeforeVerification() = runTest {
        vault.save(first)
        val store = open()
        vault.writeFails = true
        var verified = false
        verify = { verified = true }
        store.refresh()
        runCurrent()
        assertEquals(AccountOperation.StorageError, store.operation.value)
        assertEquals(AccountAccess.Pending, store.state.value?.access)
        assertFalse(verified)
        advanceTimeBy(120_000)
        assertEquals(2, refreshes.size)
        store.close()
    }

    @Test
    fun coldStartAndRenewalOnlyUseLatestRefreshToken() = runTest {
        val initial = open()
        initial.login("a@example.invalid", "fake-password")
        runCurrent()
        assertEquals(AccountAccess.Active, initial.state.value?.access)
        assertFalse(vault.value!!.contains("first-access"))
        assertFalse(vault.value!!.contains("fake-password"))
        initial.close()
        val restored = open()
        assertEquals("a", restored.state.value?.userId)
        assertEquals(listOf("first-refresh"), refreshes)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(listOf("first-refresh", "next-refresh"), refreshes)
        restored.close()
        advanceTimeBy(120_000)
        assertEquals(2, refreshes.size)
    }

    @Test
    fun verificationOutageKeepsRotatedCredentialForRetry() = runTest {
        vault.save(first)
        verify = { throw AuthUnavailable() }
        val store = open()
        assertEquals(AccountOperation.Unavailable, store.operation.value)
        assertEquals(AccountAccess.Pending, store.state.value?.access)
        assertEquals(next.refresh, vault.restore()?.refresh)
        verify = {}
        store.refresh()
        store.refresh()
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        assertEquals(listOf(first.refresh, next.refresh), refreshes)
        store.close()
    }

    @Test
    fun identityMismatchOrRejectionClearsCredentials() = runTest {
        for (mismatch in listOf(true, false)) {
            vault.save(first)
            next = if (mismatch) Tokens("b", "wrong", "wrong", 120) else first
            verify = { if (!mismatch) throw AuthRejected() }
            val store = open()
            assertNull(vault.value)
            assertEquals(AccountAccess.ReauthenticationRequired, store.state.value?.access)
            assertEquals(AccountOperation.Rejected, store.operation.value)
            store.close()
        }
    }

    @Test
    fun replacedCredentialsStopRenewalWithoutDeletingAnotherAccount() = runTest {
        vault.save(first)
        val store = open()
        vault.save(Tokens("b", "other", "replacement", 120))
        store.refresh()
        runCurrent()
        assertEquals(AccountAccess.ReauthenticationRequired, store.state.value?.access)
        assertEquals("b", vault.restore()?.uid)
        advanceTimeBy(120_000)
        assertEquals(listOf(first.refresh), refreshes)
        store.close()
    }

    @Test
    fun signingOutWhileVerificationIsPendingCannotRestoreAccount() = runTest {
        vault.save(first)
        verify = { awaitCancellation() }
        val store = open()
        store.signOut()
        runCurrent()
        assertNull(store.state.value)
        assertNull(vault.value)
        assertEquals(AccountOperation.Idle, store.operation.value)
        store.close()
    }

    @Test
    fun guestDoesNotNeedCloudConfigurationAndLockedStorageCanRetry() = runTest {
        vault.save(first)
        vault.locked = true
        val guest = open(null)
        assertEquals(AccountOperation.Unconfigured, guest.operation.value)
        assertNull(guest.state.value)
        guest.close()
        val store = open()
        assertEquals(AccountOperation.StorageError, store.operation.value)
        vault.locked = false
        store.refresh()
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        store.close()
    }
}

package com.lazynotes.shared.account

import com.lazynotes.shared.profile.CountingProfileService
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class AccountStoreTest {
    private val vault = MemoryVault()
    private val initialTokens = AuthTokens("a", "first-access", "first-refresh", 120)
    private var refreshedTokens = AuthTokens("a", "next-access", "next-refresh", 120)
    private val refreshRequests = mutableListOf<String>()
    private var onVerifyAccess: suspend () -> Unit = {}
    private var onLogin: () -> AuthTokens = { initialTokens }
    private val authApi = object : AuthApi {
        override suspend fun login(email: String, password: String) = onLogin()
        override suspend fun refresh(refreshToken: String): AuthTokens {
            refreshRequests += refreshToken
            return refreshedTokens
        }

        override suspend fun verifyAccess(tokens: AuthTokens): String {
            onVerifyAccess()
            return "a@example.invalid"
        }
    }

    private fun TestScope.openStore(api: AuthApi? = authApi): AccountStore =
        AccountStore(
            backgroundScope,
            api,
            vault,
            StandardTestDispatcher(testScheduler)
        ).also { runCurrent() }

    // 网络刷新一直挂起时，首次可见的导航必须已经指向本地账号，不能先打开游客库。
    @Test
    fun coldStartPublishesAccountBeforeNetworkAndNeverMountsGuest() = runTest {
        vault.saveSession(initialTokens)
        val network = CompletableDeferred<AuthTokens>()
        val slowApi = object : AuthApi by authApi {
            override suspend fun refresh(refreshToken: String) = network.await()
        }
        val store =
            AccountStore(backgroundScope, slowApi, vault, StandardTestDispatcher(testScheduler))
        val snapshots = mutableListOf<SessionNavigationState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            store.navigation.toList(
                snapshots
            )
        }
        assertFalse(store.isSessionReady)
        runCurrent()
        val key = assertNotNull(store.state.value?.sessionKey)
        assertEquals(AccountAccess.Pending, store.state.value?.access)
        assertEquals(
            listOf(SessionNavigationState(false, null), SessionNavigationState(true, key)),
            snapshots
        )
        network.complete(refreshedTokens)
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        assertEquals(2, snapshots.size)
        store.signOut()
        runCurrent()
        assertEquals(SessionNavigationState(true, null), snapshots.last())
        assertEquals(3, snapshots.size)
        store.close()
    }

    @Test
    fun emptyVaultOpensGuestOnlyAfterLocalRead() = runTest {
        val store =
            AccountStore(backgroundScope, authApi, vault, StandardTestDispatcher(testScheduler))
        assertFalse(store.isSessionReady)
        runCurrent()
        assertEquals(SessionNavigationState(true, null), store.navigation.value)
        assertTrue(refreshRequests.isEmpty())
        store.close()
    }

    // 交互登录要等核验成功才切换空间。续期不切栈，同一账号退出再登录必须换代。
    @Test
    fun navigationChangesOnlyAfterVerifiedLoginSignOutAndRelogin() = runTest {
        val store = openStore()
        val guest = SessionNavigationState(true, null)
        val snapshots = mutableListOf<SessionNavigationState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            store.navigation.toList(snapshots)
        }
        val access = CompletableDeferred<Unit>()
        onVerifyAccess = { access.await() }
        val login = async { store.signInInteractive("a@example.invalid", "fake") }
        runCurrent()
        assertFalse(login.isCompleted)
        assertEquals(listOf(guest), snapshots)

        access.complete(Unit)
        assertNull(login.await())
        val first = assertNotNull(store.state.value)
        val signedIn = SessionNavigationState(true, first.sessionKey)
        assertEquals(listOf(guest, signedIn), snapshots)

        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(listOf(initialTokens.refreshToken), refreshRequests)
        assertEquals(AccountAccess.Active, store.state.value?.access)
        assertEquals(first.sessionKey, store.state.value?.sessionKey)
        assertEquals(listOf(guest, signedIn), snapshots)

        store.signOut()
        runCurrent()
        assertEquals(listOf(guest, signedIn, guest), snapshots)
        assertNull(store.signInInteractive("a@example.invalid", "fake"))
        val second = assertNotNull(store.state.value)
        assertEquals(first.userId, second.userId)
        assertNotEquals(first.sessionKey, second.sessionKey)
        assertEquals(
            listOf(guest, signedIn, guest, SessionNavigationState(true, second.sessionKey)),
            snapshots,
        )
        store.close()
    }

    @Test
    fun coldStartAndRenewalOnlyUseLatestRefreshToken() = runTest {
        val initial = openStore()
        assertNull(initial.signInInteractive("a@example.invalid", "fake-password"))
        runCurrent()
        assertEquals(AccountAccess.Active, initial.state.value?.access)
        assertFalse(vault.value!!.contains("first-access"))
        assertFalse(vault.value!!.contains("fake-password"))
        initial.close()
        val restored = openStore()
        assertEquals("a", restored.state.value?.userId)
        assertEquals("a@example.invalid", restored.state.value?.email)
        assertFalse(vault.value!!.contains("a@example.invalid"))
        assertEquals(listOf("first-refresh"), refreshRequests)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(listOf("first-refresh", "next-refresh"), refreshRequests)
        restored.close()
        advanceTimeBy(120_000)
        assertEquals(2, refreshRequests.size)
    }

    @Test
    fun noteRetryRestoresPendingSessionAndFetchesProfileOnceOnActivation() = runTest {
        vault.saveSession(initialTokens)
        onVerifyAccess = { throw AuthUnavailableException() }
        val profiles = CountingProfileService()
        val store = AccountStore(
            backgroundScope,
            authApi,
            vault,
            StandardTestDispatcher(testScheduler),
            profileService = profiles,
        )
        runCurrent()
        assertEquals(AccountAccess.Pending, store.state.value?.access)
        assertEquals(0, profiles.reads)
        onVerifyAccess = {}
        store.requestNoteSync()
        store.requestNoteSync()
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        assertEquals(
            listOf(initialTokens.refreshToken, refreshedTokens.refreshToken),
            refreshRequests
        )
        assertEquals(1, profiles.reads)
        store.close()
    }

    @Test
    fun verificationOutageKeepsRotatedCredentialForRetry() = runTest {
        vault.saveSession(initialTokens)
        onVerifyAccess = { throw AuthUnavailableException() }
        val store = openStore()
        assertEquals(AccountOperation.Unavailable, store.operation.value)
        assertEquals(AccountAccess.Pending, store.state.value?.access)
        assertEquals(refreshedTokens.refreshToken, vault.readSession()?.refreshToken)
        onVerifyAccess = {}
        store.refresh()
        store.refresh()
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        assertEquals(
            listOf(initialTokens.refreshToken, refreshedTokens.refreshToken),
            refreshRequests
        )
        store.close()
    }

    @Test
    fun identityMismatchOrRejectionClearsCredentials() = runTest {
        for (mismatch in listOf(true, false)) {
            vault.saveSession(initialTokens)
            refreshedTokens =
                if (mismatch) AuthTokens("b", "wrong", "wrong", 120) else initialTokens
            onVerifyAccess = { if (!mismatch) throw AuthRejectedException() }
            val store = openStore()
            assertNull(vault.value)
            assertEquals(AccountAccess.ReauthenticationRequired, store.state.value?.access)
            assertEquals(AccountOperation.Rejected, store.operation.value)
            store.close()
        }
    }

    @Test
    fun deniedCurrentIdentityStopsRenewalAndRequiresLogin() = runTest {
        vault.saveSession(initialTokens)
        val store = openStore()
        onVerifyAccess = { throw AuthRejectedException() }
        store.refresh()
        runCurrent()
        assertEquals(AccountOperation.Rejected, store.operation.value)
        assertEquals(AccountAccess.ReauthenticationRequired, store.state.value?.access)
        assertNull(vault.value)
        advanceTimeBy(120_000)
        assertEquals(
            listOf(initialTokens.refreshToken, refreshedTokens.refreshToken),
            refreshRequests
        )
        onVerifyAccess = {}
        assertNull(store.signInInteractive("a@example.invalid", "fake"))
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        store.close()
    }

    @Test
    fun activeSessionRejectsDirectInteractiveLogin() = runTest {
        vault.saveSession(initialTokens)
        val store = openStore()
        val original = store.state.value
        onLogin = { AuthTokens("b", "other", "other-refresh", 120) }
        assertEquals(
            AuthFailureReason.ServiceUnavailable,
            store.signInInteractive("b@example.invalid", "fake")
        )
        assertSame(original, store.state.value)
        assertEquals(refreshedTokens.refreshToken, vault.readSession()?.refreshToken)
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals(
            listOf(initialTokens.refreshToken, refreshedTokens.refreshToken),
            refreshRequests
        )
        store.close()
    }

    @Test
    fun failedLoginFromGuestLeavesGuestAndVaultClean() = runTest {
        val store = openStore()
        onLogin = { throw AuthRejectedException() }
        assertEquals(
            AuthFailureReason.InvalidCredentials,
            store.signInInteractive("a@example.invalid", "wrong")
        )
        assertNull(store.state.value)
        assertNull(vault.value)
        onLogin = { AuthTokens("b", "other", "other-refresh", 120) }
        onVerifyAccess = { throw AuthRejectedException() }
        assertEquals(
            AuthFailureReason.AccountRejected,
            store.signInInteractive("b@example.invalid", "fake")
        )
        assertNull(store.state.value)
        assertNull(vault.value)
        store.close()
    }

    @Test
    fun loginCancelsInFlightColdStartRefresh() = runTest {
        // 冷启动自动刷新卡在网络请求时，用户主动登录不能被静默丢弃。
        vault.saveSession(initialTokens)
        onVerifyAccess = { awaitCancellation() }
        val store = openStore()
        assertEquals(AccountOperation.Working, store.operation.value)
        onVerifyAccess = {}
        onLogin = { AuthTokens("b", "b-access", "b-refresh", 120) }
        var failure: AuthFailureReason? = AuthFailureReason.ServiceUnavailable
        launch { failure = store.signInInteractive("b@example.invalid", "fake") }
        runCurrent()
        assertNull(failure)
        assertEquals(AccountOperation.Idle, store.operation.value)
        assertEquals("b", store.state.value?.userId)
        assertEquals(AccountAccess.Active, store.state.value?.access)
        store.close()
    }

    @Test
    fun corruptedCredentialsAreClearedAndFallBackToGuest() = runTest {
        // 本地凭据格式损坏时应清理并回退为游客态，不能永久卡在 StorageError。
        vault.value = "{broken-json"
        val store = openStore()
        assertEquals(AccountOperation.Idle, store.operation.value)
        assertNull(store.state.value)
        assertNull(vault.value)
        store.close()
    }

    @Test
    fun signOutDuringWriteClearsTheCompletedWrite() = runTest {
        val store = openStore()
        // 测试调度器在同一线程执行存储回调，模拟写入已开始且无法取消。
        vault.beforeWrite = store::signOut
        launch { store.signInInteractive("a@example.invalid", "fake") }
        runCurrent()
        assertEquals(AccountOperation.Idle, store.operation.value)
        assertNull(store.state.value)
        assertNull(vault.value)
        store.close()
    }

    @Test
    fun signingOutWhileVerificationIsPendingCannotRestoreAccount() = runTest {
        vault.saveSession(initialTokens)
        onVerifyAccess = { awaitCancellation() }
        val store = openStore()
        store.signOut()
        runCurrent()
        assertNull(store.state.value)
        assertNull(vault.value)
        assertEquals(AccountOperation.Idle, store.operation.value)
        store.close()
    }

    @Test
    fun failedSignOutCanBeRetriedWithSignOut() = runTest {
        vault.saveSession(initialTokens)
        val store = openStore()
        vault.locked = true
        store.signOut()
        runCurrent()
        assertEquals(AccountOperation.StorageError, store.operation.value)
        assertNull(store.state.value)
        assertNotNull(vault.value)
        vault.locked = false
        // 解锁回前台不能恢复刚刚明确退出的身份，清理重试必须由退出流程接管。
        store.requestSync()
        runCurrent()
        assertNull(store.state.value)
        assertEquals(1, refreshRequests.size)
        assertEquals(AccountOperation.StorageError, store.operation.value)
        store.signOut()
        runCurrent()
        assertEquals(AccountOperation.Idle, store.operation.value)
        assertNull(vault.value)
        store.close()
    }

    @Test
    fun failedRotationWritePausesAccessBeforeVerification() = runTest {
        vault.saveSession(initialTokens)
        val store = openStore()
        vault.writeFails = true
        var verified = false
        onVerifyAccess = { verified = true }
        store.refresh()
        runCurrent()
        assertEquals(AccountOperation.StorageError, store.operation.value)
        assertEquals(AccountAccess.Pending, store.state.value?.access)
        assertFalse(verified)
        advanceTimeBy(120_000)
        assertEquals(2, refreshRequests.size)
        store.close()
    }

    @Test
    fun guestDoesNotNeedCloudConfigurationAndLockedStorageCanRetry() = runTest {
        vault.saveSession(initialTokens)
        vault.locked = true
        val guest = openStore(null)
        assertTrue(guest.isSessionReady)
        assertEquals(AccountOperation.Unconfigured, guest.operation.value)
        assertNull(guest.state.value)
        guest.close()
        val store = openStore()
        assertEquals(AccountOperation.StorageError, store.operation.value)
        assertEquals(SessionNavigationState(true, null), store.navigation.value)
        vault.locked = false
        store.requestSync()
        assertTrue(store.isSessionReady)
        runCurrent()
        assertEquals(AccountAccess.Active, store.state.value?.access)
        assertEquals(assertNotNull(store.state.value).sessionKey, store.navigation.value.sessionKey)
        store.close()
    }

    @Test
    fun canOpenAuthAllowsGuestAndExpiredSessionAndBlocksUnconfiguredOrActiveOrDeleting() = runTest {
        val unconfigured = openStore(null)
        assertFalse(unconfigured.canOpenAuth())
        unconfigured.close()

        val store = openStore()
        // 游客态已配置环境，允许打开认证页。
        assertTrue(store.canOpenAuth())

        // 登录进入 Active 后不允许直接打开认证页切号。
        assertNull(store.signInInteractive("a@example.invalid", "fake"))
        assertFalse(store.canOpenAuth())

        // 凭据失效需要重新登录时，允许重新打开认证页。
        onVerifyAccess = { throw AuthRejectedException("expired") }
        store.refresh()
        runCurrent()
        assertEquals(AccountAccess.ReauthenticationRequired, store.state.value?.access)
        assertTrue(store.canOpenAuth())

        // 注销弹窗已开启时禁止打开认证页。
        store.exits.requestDeleteAccount()
        assertFalse(store.canOpenAuth())
        store.close()
    }
}

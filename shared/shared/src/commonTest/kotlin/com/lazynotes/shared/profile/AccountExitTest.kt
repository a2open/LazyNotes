package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountOperation
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.AuthApi
import com.lazynotes.shared.account.AuthRejectedException
import com.lazynotes.shared.account.AuthTokens
import com.lazynotes.shared.account.MemoryVault
import com.lazynotes.shared.account.SessionScope
import com.lazynotes.shared.notes.ProfileStatsRepository
import com.lazynotes.shared.notes.SpaceCounts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AccountExitTest {
    private class FakeAuthApi : AuthApi {
        var accountDeleted = false
        override suspend fun login(email: String, password: String) =
            AuthTokens("u-1", "access-1", "refresh-1", 120)

        override suspend fun refresh(refreshToken: String): AuthTokens {
            if (accountDeleted) throw AuthRejectedException("deleted")
            return AuthTokens("u-1", "access-2", "refresh-2", 120)
        }

        override suspend fun verifyAccess(tokens: AuthTokens): String? {
            if (accountDeleted) throw AuthRejectedException("deleted")
            return "xiaoman@example.com"
        }
    }

    private class FakeExitService : AccountExitService {
        var sendCodeFails = false
        var outcomes = ArrayDeque<DeleteRemoteOutcome>()
        val deleteCalls = mutableListOf<Pair<String, Boolean>>()

        override suspend fun sendDeleteVerificationCode(owner: SessionScope, email: String) {
            if (sendCodeFails) error("smtp unavailable")
        }

        override suspend fun deleteAccount(
            owner: SessionScope,
            verificationCode: String,
            resumingCleanup: Boolean,
        ): DeleteRemoteOutcome {
            deleteCalls += verificationCode to resumingCleanup
            return if (outcomes.isNotEmpty()) outcomes.removeFirst() else DeleteRemoteOutcome.Completed
        }
    }

    private val emptyStats = object : ProfileStatsRepository {
        override fun observeCounts(): Flow<SpaceCounts> = MutableStateFlow(SpaceCounts(3, 1))
    }

    private suspend fun TestScope.createSignedInEnv(
        vault: MemoryVault = MemoryVault(),
        authApi: FakeAuthApi = FakeAuthApi(),
        exitService: FakeExitService = FakeExitService(),
        clearedUsers: MutableList<String> = mutableListOf(),
        discardedAvatars: MutableList<String> = mutableListOf(),
        clearData: suspend (String) -> Unit = { clearedUsers += it },
    ): Pair<AccountStore, ProfileStore> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val accountStore = AccountStore(backgroundScope, authApi, vault, dispatcher, exitService)
        runCurrent()
        assertNull(accountStore.signInInteractive("xiaoman@example.com", "secret"))
        runCurrent()
        val scope = requireNotNull(accountStore.state.value?.scope)
        accountStore.session.publishNickname(scope, "小满")
        accountStore.session.publishAvatar(scope, "/cache/avatars/old.jpg")
        val profileStore = ProfileStore(
            parent = backgroundScope,
            statsRepository = { emptyStats },
            session = accountStore.session,
            exitCoordinator = accountStore.exits,
            onClearLocalAccountData = clearData,
            discardCachedAvatar = { discardedAvatars += it },
            ioDispatcher = dispatcher,
        )
        runCurrent()
        return accountStore to profileStore
    }

    // 02.5：退出取消保持登录态；确认退出清理本机凭据但不删除账号本地未同步数据；存储锁定失败可重试。
    @Test
    fun signOutCancelRetryAndPreservesLocalAccountData() = runTest {
        val vault = MemoryVault()
        val clearedUsers = mutableListOf<String>()
        val discardedAvatars = mutableListOf<String>()
        val (accountStore, profileStore) = createSignedInEnv(
            vault = vault,
            clearedUsers = clearedUsers,
            discardedAvatars = discardedAvatars,
        )

        // 取消退出：登录态与昵称不受影响。
        profileStore.requestSignOut()
        assertNotNull(profileStore.snapshot.signOutDialog)
        profileStore.dismissSignOutDialog()
        assertNull(profileStore.snapshot.signOutDialog)
        assertTrue(profileStore.snapshot.identity.signedIn)
        assertEquals("小满", profileStore.snapshot.identity.timelineTitle)

        // 存储锁定时退出：内存身份已移除，弹窗保留重试状态。
        vault.clearFails = true
        profileStore.requestSignOut()
        profileStore.confirmSignOut()
        runCurrent()
        assertFalse(profileStore.snapshot.identity.signedIn)
        assertEquals(AccountOperation.StorageError, accountStore.operation.value)
        assertEquals(true, profileStore.snapshot.signOutDialog?.failed)

        // 解锁后重试退出：彻底清理本机凭据，且不触发注销才执行的本地账号数据删除。
        vault.clearFails = false
        profileStore.confirmSignOut()
        runCurrent()
        assertNull(profileStore.snapshot.signOutDialog)
        assertNull(vault.value)
        assertEquals(AccountOperation.Idle, accountStore.operation.value)
        assertEquals("懒人笔记", profileStore.snapshot.identity.timelineTitle)
        assertTrue(clearedUsers.isEmpty())
        assertTrue(discardedAvatars.isEmpty())
        profileStore.close()
        accountStore.close()
    }

    // 02.5：注销覆盖取消、发码失败、验证码错误与过期、远端失败，均保留账号在线与可恢复状态。
    @Test
    fun deleteAccountHandlesCancelCodeErrorsAndRemoteFailureRecoverably() = runTest {
        val exitService = FakeExitService()
        val (accountStore, profileStore) = createSignedInEnv(exitService = exitService)

        // 取消注销保留账号。
        profileStore.requestDeleteAccount()
        assertEquals(
            DeleteAccountStep.ConfirmImpact,
            profileStore.snapshot.deleteAccountDialog?.step
        )
        profileStore.dismissDeleteAccountDialog()
        assertNull(profileStore.snapshot.deleteAccountDialog)
        assertTrue(profileStore.snapshot.accountActive)

        // 发码失败后重试成功进入验证阶段。
        exitService.sendCodeFails = true
        profileStore.requestDeleteAccount()
        profileStore.sendDeleteCode()
        runCurrent()
        assertEquals(
            DeleteAccountStep.ConfirmImpact,
            profileStore.snapshot.deleteAccountDialog?.step
        )
        assertEquals(
            DeleteAccountError.SendCodeFailed,
            profileStore.snapshot.deleteAccountDialog?.error
        )

        exitService.sendCodeFails = false
        profileStore.sendDeleteCode()
        runCurrent()
        assertEquals(DeleteAccountStep.VerifyEmail, profileStore.snapshot.deleteAccountDialog?.step)
        assertFalse(profileStore.snapshot.deleteAccountDialog!!.canConfirmDelete)

        // 验证码错误、验证码过期、远端故障均不冻结不登出账号。
        exitService.outcomes.addLast(DeleteRemoteOutcome.InvalidCode)
        exitService.outcomes.addLast(DeleteRemoteOutcome.ExpiredCode)
        exitService.outcomes.addLast(DeleteRemoteOutcome.Unavailable)

        profileStore.updateDeleteCode("111111")
        profileStore.confirmDeleteAccount()
        runCurrent()
        assertEquals(
            DeleteAccountError.CodeInvalid,
            profileStore.snapshot.deleteAccountDialog?.error
        )
        assertTrue(profileStore.snapshot.accountActive)

        profileStore.updateDeleteCode("000000")
        profileStore.confirmDeleteAccount()
        runCurrent()
        assertEquals(
            DeleteAccountError.CodeExpired,
            profileStore.snapshot.deleteAccountDialog?.error
        )
        assertTrue(profileStore.snapshot.accountActive)

        profileStore.updateDeleteCode("123456")
        profileStore.confirmDeleteAccount()
        runCurrent()
        assertEquals(
            DeleteAccountError.RemoteFailed,
            profileStore.snapshot.deleteAccountDialog?.error
        )
        assertTrue(profileStore.snapshot.accountActive)
        assertEquals(AccountAccess.Active, accountStore.state.value?.access)
        profileStore.close()
        accountStore.close()
    }

    // 02.5：服务端清理中断后进入断点重试态（阻断同步与资料编辑），重试续跑完成后执行本地清理。
    @Test
    fun deleteAccountResumesInterruptedCleanupAndClearsLocalData() = runTest {
        val vault = MemoryVault()
        val exitService = FakeExitService().apply {
            outcomes.addLast(DeleteRemoteOutcome.CleanupInterrupted)
            outcomes.addLast(DeleteRemoteOutcome.Completed)
        }
        val clearedUsers = mutableListOf<String>()
        val discardedAvatars = mutableListOf<String>()
        val (accountStore, profileStore) = createSignedInEnv(
            vault = vault,
            exitService = exitService,
            clearedUsers = clearedUsers,
            discardedAvatars = discardedAvatars,
        )

        profileStore.requestDeleteAccount()
        profileStore.sendDeleteCode()
        runCurrent()
        profileStore.updateDeleteCode("123456")
        profileStore.confirmDeleteAccount()
        runCurrent()

        // 清理中断：账号立即失去活跃权限、阻断同步，但弹窗停留在 RetryCleanup 供续跑。
        assertEquals(AccountAccess.ReauthenticationRequired, accountStore.state.value?.access)
        assertEquals(ProfileSyncStatus.ReauthenticationRequired, profileStore.snapshot.syncStatus)
        assertEquals(
            DeleteAccountStep.RetryCleanup,
            profileStore.snapshot.deleteAccountDialog?.step
        )
        assertEquals(
            DeleteAccountError.CleanupInterrupted,
            profileStore.snapshot.deleteAccountDialog?.error
        )
        assertTrue(clearedUsers.isEmpty())

        // 点击重试续跑：resumingCleanup = true，成功后清理本地头像、账号本地数据与安全存储凭据。
        profileStore.confirmDeleteAccount()
        runCurrent()
        assertEquals(listOf("123456" to false, "123456" to true), exitService.deleteCalls)
        assertNull(profileStore.snapshot.deleteAccountDialog)
        assertFalse(profileStore.snapshot.identity.signedIn)
        assertNull(vault.value)
        assertEquals(listOf("u-1"), clearedUsers)
        assertEquals(listOf("/cache/avatars/old.jpg"), discardedAvatars)
        profileStore.close()
        accountStore.close()
    }

    // 02.5：注销远端成功后若本机凭据清理中断，既支持同进程重试，也支持进程重启后冷启动兜底清理。
    @Test
    fun deleteAccountLocalCleanupInterruptedRecoversOnRetryOrRestart() = runTest {
        val vault = MemoryVault().apply { clearFails = true }
        val authApi = FakeAuthApi()
        val exitService = FakeExitService()
        val clearedUsers = mutableListOf<String>()
        val (accountStore, profileStore) = createSignedInEnv(
            vault = vault,
            authApi = authApi,
            exitService = exitService,
            clearedUsers = clearedUsers,
        )

        profileStore.requestDeleteAccount()
        profileStore.sendDeleteCode()
        runCurrent()
        profileStore.updateDeleteCode("123456")
        authApi.accountDeleted = true
        profileStore.confirmDeleteAccount()
        runCurrent()

        // 远端已完成且本地业务数据已清理，但本机凭据清理失败，停留在 LocalCleanupRetry。
        assertEquals(listOf("u-1"), clearedUsers)
        assertEquals(
            DeleteAccountStep.LocalCleanupRetry,
            profileStore.snapshot.deleteAccountDialog?.step
        )
        assertEquals(
            DeleteAccountError.LocalCleanupFailed,
            profileStore.snapshot.deleteAccountDialog?.error
        )
        assertNotNull(vault.value)

        // 模拟应用在未重试前直接重启，解锁后冷启动核验收到已删除拒绝并自动清理残留凭据。
        profileStore.close()
        accountStore.close()
        vault.clearFails = false

        val restarted =
            AccountStore(backgroundScope, authApi, vault, StandardTestDispatcher(testScheduler))
        runCurrent()
        assertNull(vault.value)
        assertEquals(AccountAccess.ReauthenticationRequired, restarted.state.value?.access)
        assertEquals(AccountOperation.Rejected, restarted.operation.value)
        restarted.close()
    }

    // 远端已完成后，本地数据清理失败必须保留重试，不重复提交远端注销。
    @Test
    fun localDataFailureCanBeRetriedAfterDismissal() = runTest {
        var attempts = 0
        val service = FakeExitService()
        val (account, profile) = createSignedInEnv(
            exitService = service,
            clearData = {
                if (++attempts == 1) error("database busy")
            }
        )
        profile.requestDeleteAccount()
        profile.sendDeleteCode()
        runCurrent()
        profile.updateDeleteCode("123456")
        profile.confirmDeleteAccount()
        runCurrent()
        assertNull(account.state.value)
        assertEquals(
            DeleteAccountStep.LocalCleanupRetry,
            profile.snapshot.deleteAccountDialog?.step
        )
        profile.dismissDeleteAccountDialog()
        assertNull(profile.snapshot.deleteAccountDialog)
        profile.requestDeleteAccount()
        assertEquals(
            DeleteAccountStep.LocalCleanupRetry,
            profile.snapshot.deleteAccountDialog?.step
        )
        profile.confirmDeleteAccount()
        runCurrent()
        assertEquals(2, attempts)
        assertEquals(1, service.deleteCalls.size)
        assertNull(profile.snapshot.deleteAccountDialog)
        profile.close()
        account.close()
    }

    // 页面销毁不能撤销已确认的退出。
    @Test
    fun closingPageDoesNotCancelSignOut() = runTest {
        val vault = MemoryVault()
        val (account, profile) = createSignedInEnv(vault = vault)
        profile.requestSignOut()
        profile.confirmSignOut()
        profile.close()
        runCurrent()
        assertNull(account.state.value)
        assertNull(vault.value)
        assertEquals(AccountOperation.Idle, account.operation.value)
        account.close()
    }

    // 云端已冻结后离开个人主页，重新进入仍能从原断点继续，不需要重新发码。
    @Test
    fun frozenDeletionSurvivesPageRecreation() = runTest {
        val service =
            FakeExitService().apply { outcomes.addLast(DeleteRemoteOutcome.CleanupInterrupted) }
        val (account, profile) = createSignedInEnv(exitService = service)
        profile.requestDeleteAccount()
        profile.sendDeleteCode()
        runCurrent()
        profile.updateDeleteCode("123456")
        profile.confirmDeleteAccount()
        runCurrent()
        profile.dismissDeleteAccountDialog()
        assertTrue(profile.snapshot.deletionPostponed)
        profile.close()
        val reopened = ProfileStore(
            parent = backgroundScope,
            statsRepository = { emptyStats },
            session = account.session,
            exitCoordinator = account.exits,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        runCurrent()
        assertTrue(reopened.snapshot.deletionPostponed)
        reopened.requestDeleteAccount()
        assertEquals(DeleteAccountStep.RetryCleanup, reopened.snapshot.deleteAccountDialog?.step)
        reopened.confirmDeleteAccount()
        reopened.close()
        runCurrent()
        assertEquals(listOf("123456" to false, "" to true), service.deleteCalls)
        assertNull(account.state.value)
        assertNull(account.exits.dialogs.value.deletion)
        account.close()
    }

    @Test
    fun externalSignOutClosesUnconfirmedDialog() = runTest {
        val (account, profile) = createSignedInEnv()
        profile.requestSignOut()
        account.signOut()
        runCurrent()
        assertNull(profile.snapshot.signOutDialog)
        profile.close()
        account.close()
    }
}

package com.lazynotes.shared.account

import com.lazynotes.shared.profile.ProfileService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class AuthStoreTest {
    private class FakeAuthApi : AuthApi {
        var loginError: Throwable? = null
        var verifyAccessError: Throwable? = null
        var sendCodeError: Throwable? = null
        var sendCodeGate: CompletableDeferred<Unit>? = null
        var loginGate: CompletableDeferred<Unit>? = null
        var verifyError: Throwable? = null
        var signUpError: Throwable? = null
        var verifyAccessSequence: MutableList<Result<String>>? = null
        private var sentCount = 0
        private var activeChallenge: Pair<String, String>? = null
        val verificationAttempts = mutableListOf<Pair<String, String>>()
        val verifyCalls get() = verificationAttempts.size
        var signUpCalls = 0
        var verifyAccessCalls = 0
        var lastTokenUsed: String? = null

        override suspend fun login(email: String, password: String): AuthTokens {
            loginGate?.await()
            loginError?.let { throw it }
            return AuthTokens("u-login", "a-login", "r-login", 120)
        }

        override suspend fun refresh(refreshToken: String): AuthTokens =
            AuthTokens("u-login", "a-refresh", "r-refresh", 120)

        override suspend fun verifyAccess(tokens: AuthTokens): String {
            verifyAccessCalls++
            verifyAccessSequence?.takeIf { it.isNotEmpty() }?.let { seq ->
                return seq.removeAt(0).getOrThrow()
            }
            verifyAccessError?.let { throw it }
            return "xiaoman@example.com"
        }

        override suspend fun sendSignupCode(email: String): VerificationChallenge {
            sendCodeGate?.await()
            sendCodeError?.let { throw it }
            // 只有成功发码才替换有效会话。重发码保留前导零，便于检查文本传递。
            sentCount++
            val id = "vid-$sentCount"
            val code = if (sentCount == 1) "123456" else sentCount.toString().padStart(6, '0')
            activeChallenge = id to code
            return VerificationChallenge(id, 600)
        }

        override suspend fun verifyCode(verificationId: String, code: String): String {
            val attempt = verificationId to code
            verificationAttempts += attempt
            verifyError?.let { throw it }
            if (attempt != activeChallenge) {
                throw AuthActionException(AuthFailureReason.InvalidVerificationCode)
            }
            return "vtok-$verifyCalls"
        }

        override suspend fun signUp(
            email: String,
            password: String,
            verificationToken: String
        ): AuthTokens {
            signUpCalls++
            lastTokenUsed = verificationToken
            signUpError?.let { throw it }
            return AuthTokens("u-new", "a-new", "r-new", 120)
        }
    }

    private class FakeProfileService : ProfileService {
        val savedNicknames = mutableListOf<String?>()
        val uploadedAvatars = mutableListOf<String>()
        override suspend fun saveNickname(userId: String, nickname: String?): String? {
            savedNicknames += nickname
            return nickname
        }

        override suspend fun replaceAvatar(
            userId: String,
            sourcePath: String,
            previousAvatarUrl: String?
        ): String {
            uploadedAvatars += sourcePath
            return sourcePath
        }
    }

    private fun TestScope.createEnv(
        api: FakeAuthApi = FakeAuthApi(),
        profiles: FakeProfileService = FakeProfileService(),
        discarded: MutableList<String> = mutableListOf(),
    ): Triple<AccountStore, FakeProfileService, () -> AuthStore> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val account = AccountStore(
            parent = backgroundScope,
            authApi = api,
            vault = MemoryVault(),
            ioDispatcher = dispatcher,
            profileService = profiles,
            discardCachedAvatar = { discarded += it },
        )
        runCurrent()
        return Triple(account, profiles) {
            AuthStore(
                parent = backgroundScope,
                accountStore = account,
                initialMode = AuthMode.Login,
                discardCachedAvatar = { discarded += it },
                ioDispatcher = dispatcher,
            )
        }
    }

    private fun TestScope.prepareRegistration(auth: AuthStore, email: String) {
        auth.switchMode()
        auth.updateEmail(email)
        auth.sendVerificationCode()
        runCurrent()
        auth.updateVerificationCode("123456")
    }

    private fun TestScope.prepareResend(auth: AuthStore) {
        prepareRegistration(auth, "xiaoman@example.com")
        auth.updatePassword("Pass1234")
        advanceTimeBy(60_000)
        runCurrent()
        assertTrue(auth.snapshot.canSendCode)
        assertTrue(auth.snapshot.canSubmit)
    }

    // 登录成功切换会话；密码错误保持原状态并映射为 InvalidCredentials。
    @Test
    fun loginSuccessAndWrongPasswordFeedback() = runTest {
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api = api)
        val auth = openAuth()
        auth.updateEmail("xiaoman@example.com")
        auth.updatePassword("wrong")
        api.loginError = AuthRejectedException("bad credentials")
        auth.submit()
        runCurrent()
        assertNull(account.state.value)
        assertEquals(AuthFailureReason.InvalidCredentials, auth.state.value.error)

        api.loginError = null
        auth.updatePassword("Pass1234")
        auth.submit()
        runCurrent()
        assertEquals("u-login", account.state.value?.userId)
        assertEquals(AccountAccess.Active, account.state.value?.access)
        auth.close()
        account.close()
    }

    // 重发期间禁止提交，成功后必须输入新码，连续提交只核销一次新会话。
    @Test
    fun resendingCodeBlocksRegistrationUntilTheRequestCompletes() = runTest {
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api)
        val auth = openAuth()
        prepareResend(auth)

        val gate = CompletableDeferred<Unit>()
        api.sendCodeGate = gate
        auth.sendVerificationCode()
        assertFalse(auth.snapshot.canSendCode)
        assertFalse(auth.snapshot.canSubmit)
        auth.sendVerificationCode()
        auth.submit()
        runCurrent()
        assertEquals(0, api.verifyCalls)
        gate.complete(Unit)
        runCurrent()
        assertEquals("", auth.snapshot.verificationCode)
        assertEquals("Pass1234", auth.snapshot.password)
        assertEquals(VERIFICATION_RESEND_SECONDS, auth.snapshot.resendCountdownSeconds)
        assertFalse(auth.snapshot.canSubmit)
        auth.submit()
        runCurrent()
        assertEquals(0, api.verifyCalls)
        assertEquals(0, api.signUpCalls)

        auth.updateVerificationCode("000002")
        assertTrue(auth.snapshot.canSubmit)
        auth.submit()
        auth.submit()
        runCurrent()
        assertEquals(1, api.verifyCalls)
        assertEquals("vid-2" to "000002", api.verificationAttempts.single())
        assertEquals(1, api.signUpCalls)
        assertEquals(AccountAccess.Active, account.state.value?.access)
        assertEquals(account.state.value?.sessionKey, account.navigation.value.sessionKey)
        auth.close()
        account.close()
    }

    // 重发失败时原会话仍然有效，用户可以继续使用已收到的验证码。
    @Test
    fun failedResendKeepsOriginalCodeAndChallenge() = runTest {
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api)
        val auth = openAuth()
        prepareResend(auth)

        api.sendCodeError = AuthUnavailableException("offline")
        auth.sendVerificationCode()
        runCurrent()
        assertEquals(AuthFailureReason.ServiceUnavailable, auth.snapshot.error)
        assertEquals("123456", auth.snapshot.verificationCode)
        assertEquals("Pass1234", auth.snapshot.password)
        assertTrue(auth.snapshot.canSendCode)
        assertTrue(auth.snapshot.canSubmit)
        auth.submit()
        runCurrent()
        assertEquals("vid-1" to "123456", api.verificationAttempts.single())
        assertEquals(1, api.signUpCalls)
        assertEquals(AccountAccess.Active, account.state.value?.access)
        auth.close()
        account.close()
    }

    // 手动重填旧码时，新会话不能核销它，服务端拒绝后仍允许更正。
    @Test
    fun reenteredOldCodeCannotVerifyNewChallenge() = runTest {
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api)
        val auth = openAuth()
        prepareResend(auth)
        auth.sendVerificationCode()
        runCurrent()

        auth.updateVerificationCode("123456")
        auth.submit()
        runCurrent()
        assertEquals("vid-2" to "123456", api.verificationAttempts.single())
        assertEquals(AuthFailureReason.InvalidVerificationCode, auth.snapshot.error)
        assertEquals(0, api.signUpCalls)
        assertNull(account.state.value)

        auth.updateVerificationCode("000002")
        assertNull(auth.snapshot.error)
        auth.submit()
        runCurrent()
        assertEquals("vid-2" to "000002", api.verificationAttempts.last())
        assertEquals(1, api.signUpCalls)
        assertEquals(AccountAccess.Active, account.state.value?.access)
        auth.close()
        account.close()
    }

    // 切换登录与注册保留邮箱并清空密码；修改邮箱会作废旧验证码会话与倒计时。
    @Test
    fun modeSwitchKeepsEmailAndChangingEmailInvalidatesChallenge() = runTest {
        val (_, _, openAuth) = createEnv()
        val auth = openAuth()
        auth.updateEmail("a@example.com")
        auth.updatePassword("Pass1234")
        auth.switchMode()
        assertEquals(AuthMode.Register, auth.state.value.mode)
        assertEquals("a@example.com", auth.state.value.email)
        assertEquals("", auth.state.value.password)

        auth.sendVerificationCode()
        runCurrent()
        assertTrue(auth.state.value.codeSent)
        assertEquals(VERIFICATION_RESEND_SECONDS, auth.state.value.resendCountdownSeconds)

        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(VERIFICATION_RESEND_SECONDS - 5, auth.state.value.resendCountdownSeconds)

        auth.updateEmail("b@example.com")
        assertFalse(auth.state.value.codeSent)
        assertEquals(0, auth.state.value.resendCountdownSeconds)
        auth.close()
    }

    // 注册时本地先拦弱密码不消耗验证码；注册失败后重试复用已缓存的 verification_token。
    @Test
    fun weakPasswordDoesNotVerifyAndRetryReusesVerificationToken() = runTest {
        val api = FakeAuthApi()
        val (account, profiles, openAuth) = createEnv(api = api)
        val auth = openAuth()
        prepareRegistration(auth, "new@example.com")
        auth.updatePassword("12345")
        auth.submit()
        runCurrent()
        assertEquals(AuthFailureReason.WeakPassword, auth.state.value.error)
        assertEquals(0, api.verifyCalls)

        // 合法密码 + 网络故障重试，应复用第一次换回的 vtok-1。
        api.signUpError = AuthUnavailableException("timeout")
        auth.updatePassword("Pass1234")
        auth.submit()
        runCurrent()
        assertEquals(1, api.verifyCalls)
        assertEquals(1, api.signUpCalls)
        assertEquals("vtok-1", api.lastTokenUsed)
        assertEquals(AuthFailureReason.ServiceUnavailable, auth.state.value.error)

        api.signUpError = null
        auth.updateNickname("小满")
        auth.replaceAvatar("/cache/avatars/new.jpg")
        auth.submit()
        runCurrent()
        assertEquals(1, api.verifyCalls)
        assertEquals(2, api.signUpCalls)
        assertEquals("u-new", account.state.value?.userId)
        assertEquals("小满", account.state.value?.nickname)
        assertEquals("/cache/avatars/new.jpg", account.state.value?.avatarUrl)
        assertEquals(listOf<String?>("小满"), profiles.savedNicknames)
        assertEquals(listOf("/cache/avatars/new.jpg"), profiles.uploadedAvatars)
        auth.close()
        account.close()
    }

    // 未提交注册就关闭页面时清理临时头像；昵称超过 24 字禁止提交。
    @Test
    fun closingUnsubmittedAuthDiscardsAvatarAndBlocksLongNickname() = runTest {
        val discarded = mutableListOf<String>()
        val (_, _, openAuth) = createEnv(discarded = discarded)
        val auth = openAuth()
        auth.switchMode()
        auth.updateNickname("一二三四五六七八九十一二三四五六七八九十一二三四五")
        assertTrue(auth.state.value.nicknameTooLong)
        assertFalse(auth.state.value.canSubmit)
        auth.replaceAvatar("/cache/avatars/temp1.jpg")
        auth.replaceAvatar("/cache/avatars/temp2.jpg")
        runCurrent()
        assertEquals(listOf("/cache/avatars/temp1.jpg"), discarded)
        auth.close()
        runCurrent()
        assertEquals(listOf("/cache/avatars/temp1.jpg", "/cache/avatars/temp2.jpg"), discarded)
    }

    // 主动填写「懒人」会作为自定义昵称保存并更新首页标题。
    @Test
    fun literalDefaultNicknameIsSavedAndOverridesTimelineTitle() = runTest {
        val (account, profiles, openAuth) = createEnv()
        val auth = openAuth()
        prepareRegistration(auth, "new@example.com")
        auth.updatePassword("Pass1234")
        auth.updateNickname("懒人")
        auth.submit()
        runCurrent()
        assertEquals(listOf<String?>("懒人"), profiles.savedNicknames)
        assertEquals("懒人", account.state.value?.timelineTitle)
        auth.close()
        account.close()
    }

    // 登录密码通过但服务端核验拒绝时映射为 AccountRejected；会话失效重登页自动预填原邮箱。
    @Test
    fun verifyRejectionMapsToAccountRejectedAndPrefillsReauthEmail() = runTest {
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api = api)
        val firstAuth = openAuth()
        firstAuth.updateEmail("xiaoman@example.com")
        firstAuth.updatePassword("Pass1234")
        api.verifyAccessError = AuthRejectedException("frozen")
        firstAuth.submit()
        runCurrent()
        assertEquals(AuthFailureReason.AccountRejected, firstAuth.state.value.error)
        firstAuth.close()

        val expiredScope = account.session.start("u-expired", email = "expired@example.com")
        account.session.onAccessChecked(expiredScope, AccountAccess.ReauthenticationRequired)
        val reauth = openAuth()
        assertEquals("expired@example.com", reauth.state.value.email)
        reauth.close()
        account.close()
    }

    // 注册后账号传播延迟会触发有限重试；重试耗尽后返回 AccountRejected 并清除已消费的 verification_token。
    @Test
    fun verifyAfterSignUpRetriesAndClearsConsumedToken() = runTest {
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api = api)
        val auth = openAuth()
        prepareRegistration(auth, "delay@example.com")
        auth.updatePassword("Pass1234")

        api.verifyAccessSequence = mutableListOf(
            Result.failure(AuthRejectedException("Reauthentication required")),
            Result.failure(AuthRejectedException("Reauthentication required")),
            Result.failure(AuthRejectedException("Reauthentication required")),
        )
        auth.submit()
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(AuthFailureReason.AccountRejected, auth.state.value.error)
        assertEquals(3, api.verifyAccessCalls)
        assertEquals(1, api.verifyCalls)

        // 重试提交时应重新换取 verification_token（不再复用已消费的 vtok-1）。
        api.verifyAccessSequence = mutableListOf(
            Result.failure(AuthRejectedException("Reauthentication required")),
            Result.success("delay@example.com"),
        )
        auth.submit()
        runCurrent()
        advanceTimeBy(500)
        runCurrent()
        assertEquals(2, api.verifyCalls)
        assertEquals("vtok-2", api.lastTokenUsed)
        assertEquals("u-new", account.state.value?.userId)
        assertEquals("delay@example.com", account.state.value?.email)
        auth.close()
        account.close()
    }

    // 提交在途被退出操作取消时，AuthStore 必须复位 submitting 并避免表单卡死。
    @Test
    fun cancelledInteractiveLoginResetsSubmitting() = runTest {
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api = api)
        val auth = openAuth()
        auth.updateEmail("xiaoman@example.com")
        auth.updatePassword("Pass1234")
        api.loginGate = CompletableDeferred()
        auth.submit()
        runCurrent()
        assertTrue(auth.state.value.submitting)

        account.signOut()
        runCurrent()
        assertFalse(auth.state.value.submitting)
        assertEquals(AuthFailureReason.ServiceUnavailable, auth.state.value.error)
        auth.close()
        account.close()
    }

    // 发码在途切换模式或修改邮箱会取消旧请求且不污染状态；旧验证码错误随邮箱变更清除。
    @Test
    fun switchingModeOrChangingEmailCancelsInFlightSendAndClearsCodeError() = runTest {
        val api = FakeAuthApi()
        val (_, _, openAuth) = createEnv(api = api)
        val auth = openAuth()
        auth.switchMode()
        auth.updateEmail("first@example.com")
        val gate = CompletableDeferred<Unit>()
        api.sendCodeGate = gate
        auth.sendVerificationCode()
        runCurrent()
        assertTrue(auth.state.value.sendingCode)

        auth.switchMode()
        assertEquals(AuthMode.Login, auth.state.value.mode)
        assertFalse(auth.state.value.sendingCode)
        api.sendCodeError = AuthActionException(AuthFailureReason.EmailAlreadyRegistered)
        gate.complete(Unit)
        runCurrent()
        assertNull(auth.state.value.error)

        // 改邮箱应清除旧验证码会话与验证码错误。
        auth.switchMode()
        api.sendCodeGate = null
        api.sendCodeError = null
        auth.sendVerificationCode()
        runCurrent()
        api.verifyError = AuthActionException(AuthFailureReason.InvalidVerificationCode)
        auth.updateVerificationCode("111111")
        auth.updatePassword("Pass1234")
        auth.submit()
        runCurrent()
        assertEquals(AuthFailureReason.InvalidVerificationCode, auth.state.value.error)

        auth.updateEmail("second@example.com")
        assertNull(auth.state.value.error)
        assertFalse(auth.state.value.codeSent)
        auth.close()
    }

    // 提交中和页面关闭后到达的缩略图都应被回收，不得写入注册表单。
    @Test
    fun replaceAvatarWhileSubmittingDiscardsOrphanFile() = runTest {
        val discarded = mutableListOf<String>()
        val api = FakeAuthApi()
        val (account, _, openAuth) = createEnv(api = api, discarded = discarded)
        val auth = openAuth()
        prepareRegistration(auth, "a@example.com")
        auth.updatePassword("Pass1234")
        api.signUpError = AuthUnavailableException("offline")
        auth.submit()
        assertTrue(auth.state.value.submitting)
        auth.replaceAvatar("/cache/avatars/submitting.jpg")
        assertNull(auth.state.value.avatarPath)
        runCurrent()
        assertEquals(listOf("/cache/avatars/submitting.jpg"), discarded)

        // 先确认提交已结束，确保下一次回收只由关闭页面触发。
        assertFalse(auth.state.value.submitting)
        auth.close()
        auth.replaceAvatar("/cache/avatars/late.jpg")
        runCurrent()
        assertEquals(listOf("/cache/avatars/submitting.jpg", "/cache/avatars/late.jpg"), discarded)
        account.close()
    }

    // 注册激活新 sessionKey 立即触发页面销毁（auth.close()）时，不得误删已移交的待上传头像文件。
    @Test
    fun closingAuthImmediatelyOnSessionChangeDoesNotDeleteTransferredAvatar() = runTest {
        val discarded = mutableListOf<String>()
        val api = FakeAuthApi()
        val (account, profile, openAuth) = createEnv(api = api, discarded = discarded)
        val auth = openAuth()
        val closer = backgroundScope.launch {
            account.state.collect { state ->
                if (state != null) auth.close()
            }
        }
        prepareRegistration(auth, "race@example.com")
        auth.updatePassword("Pass1234")
        auth.replaceAvatar("/cache/avatars/transferred.jpg")
        auth.submit()
        runCurrent()

        assertEquals("u-new", account.state.value?.userId)
        assertEquals(listOf("/cache/avatars/transferred.jpg"), profile.uploadedAvatars)
        assertEquals("/cache/avatars/transferred.jpg", account.state.value?.avatarUrl)
        assertTrue(discarded.isEmpty())
        closer.cancel()
        account.close()
    }
}

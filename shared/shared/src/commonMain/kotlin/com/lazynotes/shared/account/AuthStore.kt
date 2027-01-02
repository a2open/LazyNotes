package com.lazynotes.shared.account

import com.lazynotes.shared.profile.ProfileInputRules
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 验证码发送后的本地重发冷却时间（秒）。 */
internal const val VERIFICATION_RESEND_SECONDS = 60

/**
 * 登录与注册页面状态机，每个页面实例独占一个。
 * 平台需在主线程创建、调用与关闭；离开页面时调用 [close] 取消倒计时并回收未提交的临时头像文件。
 */
@KNExportClass
class AuthStore internal constructor(
    parent: CoroutineScope,
    private val accountStore: AccountStore?,
    initialMode: AuthMode = AuthMode.Login,
    private val discardCachedAvatar: (String) -> Unit = accountStore?.discardCachedAvatar ?: {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])

    /** 鸿蒙表单订阅随页面会话关闭。 */
    internal val scope = CoroutineScope(parent.coroutineContext + lifetime)

    private val prefillEmail = accountStore?.state?.value
        ?.takeIf { it.access == AccountAccess.ReauthenticationRequired }
        ?.email
        .orEmpty()

    private val mutable = MutableStateFlow(
        AuthState(
            mode = initialMode,
            email = prefillEmail,
            configured = accountStore?.isConfigured == true,
        ),
    )

    /** 只读认证表单状态流；[close] 不会结束该流，调用方离开页面时需取消收集任务。 */
    val state: StateFlow<AuthState> = mutable.asStateFlow()

    /** 当前最新不可变快照。 */
    @KNExportField
    val snapshot: AuthState get() = mutable.value

    private var countdownJob: Job? = null
    private var sendCodeJob: Job? = null

    /** 当前有效验证码会话绑定的规范化邮箱与 ID。 */
    private var challengeEmail: String? = null
    private var verificationId: String? = null

    /** 已核销成功的 `verification_token` 及对应三元组，防止注册重试时因单次核销失效。 */
    private var cachedToken: Triple<String, String, String>? = null
    private var cachedVerificationToken: String? = null

    /** 注册成功交由 [AccountStore] 托管头像后为 true，关闭页面时不再删除该临时文件。 */
    private var avatarTransferred = false

    /** 在登录与注册模式之间切换；取消在途发码，保留已输入邮箱，清空密码与旧错误。 */
    @KNExportFunction
    fun switchMode() {
        val old = snapshot
        if (!lifetime.isActive || old.submitting) return
        sendCodeJob?.cancel()
        val nextMode = if (old.mode == AuthMode.Login) AuthMode.Register else AuthMode.Login
        publish(old.copy(mode = nextMode, password = "", sendingCode = false, error = null))
    }

    /** 更新邮箱输入；若与已发码邮箱不同则作废旧验证码会话、倒计时及验证码错误。 */
    @KNExportFunction
    fun updateEmail(input: String) {
        val old = snapshot
        if (!lifetime.isActive || old.submitting) return
        val normalized = AuthInputRules.normalizeEmail(input)
        val emailChanged = normalized != AuthInputRules.normalizeEmail(old.email)
        if (emailChanged) sendCodeJob?.cancel()
        val challengeInvalidated = challengeEmail != null && normalized != challengeEmail
        if (challengeInvalidated) resetChallenge()
        val clearedError = if (challengeInvalidated) {
            old.error.withoutReasons(
                AuthFailureReason.InvalidEmail,
                AuthFailureReason.InvalidCredentials,
                AuthFailureReason.EmailAlreadyRegistered,
                AuthFailureReason.InvalidVerificationCode,
                AuthFailureReason.VerificationExpired,
            )
        } else {
            old.error.withoutReasons(
                AuthFailureReason.InvalidEmail,
                AuthFailureReason.InvalidCredentials,
                AuthFailureReason.EmailAlreadyRegistered,
            )
        }
        publish(
            old.copy(
                email = input,
                sendingCode = if (emailChanged) false else old.sendingCode,
                codeSent = if (challengeInvalidated) false else old.codeSent,
                resendCountdownSeconds = if (challengeInvalidated) 0 else old.resendCountdownSeconds,
                verificationCode = if (challengeInvalidated) "" else old.verificationCode,
                error = clearedError,
            ),
        )
    }

    /** 更新密码输入并清除密码相关错误。 */
    @KNExportFunction
    fun updatePassword(input: String) {
        val old = snapshot
        if (!lifetime.isActive || old.submitting) return
        publish(
            old.copy(
                password = input,
                error = old.error.withoutReasons(
                    AuthFailureReason.InvalidCredentials,
                    AuthFailureReason.WeakPassword,
                ),
            ),
        )
    }

    /** 更新邮箱验证码输入并清除验证码相关错误。 */
    @KNExportFunction
    fun updateVerificationCode(input: String) {
        val old = snapshot
        if (!lifetime.isActive || old.submitting) return
        publish(
            old.copy(
                verificationCode = input,
                error = old.error.withoutReasons(
                    AuthFailureReason.InvalidVerificationCode,
                    AuthFailureReason.VerificationExpired,
                ),
            ),
        )
    }

    /** 更新注册时可选的自定义昵称，并即时检查字数上限。 */
    @KNExportFunction
    fun updateNickname(input: String) {
        val old = snapshot
        if (!lifetime.isActive || old.submitting) return
        publish(
            old.copy(
                nickname = input,
                nicknameTooLong = !ProfileInputRules.isNicknameValid(input),
            ),
        )
    }

    /** 选择或更换注册阶段待提交的本地头像缩略图，同时清理上一张未提交的临时文件。 */
    @KNExportFunction
    fun replaceAvatar(sourcePath: String) {
        val next = sourcePath.trim().takeIf { it.isNotEmpty() } ?: return
        val old = snapshot
        if (!lifetime.isActive || old.submitting) {
            discardAvatar(next)
            return
        }
        val previous = old.avatarPath
        if (previous != null && previous != next) discardAvatar(previous)
        publish(old.copy(avatarPath = next))
    }

    /** 移除注册阶段已选的头像并回收本地临时文件。 */
    @KNExportFunction
    fun clearAvatar() {
        val old = snapshot
        if (!lifetime.isActive || old.submitting) return
        old.avatarPath?.let(::discardAvatar)
        publish(old.copy(avatarPath = null))
    }

    /** 发码成功后清空旧验证码并开始 60 秒倒计时，重发失败则保留原会话和输入。 */
    @KNExportFunction
    fun sendVerificationCode() {
        val old = snapshot
        val store = accountStore ?: return
        if (!lifetime.isActive || old.mode != AuthMode.Register || old.submitting || old.sendingCode) return
        if (old.resendCountdownSeconds > 0) return
        val email = AuthInputRules.normalizeEmail(old.email)
        if (!AuthInputRules.isValidEmail(email)) {
            publish(old.copy(error = AuthFailureReason.InvalidEmail))
            return
        }
        publish(old.copy(sendingCode = true, error = null))
        sendCodeJob?.cancel()
        sendCodeJob = scope.launch {
            val result = store.sendRegistrationCode(email)
            result.fold(
                onSuccess = { challenge ->
                    // 发码期间若用户已切换模式或改动邮箱，丢弃本次结果防止错配或误启倒计时。
                    if (snapshot.mode != AuthMode.Register || AuthInputRules.normalizeEmail(snapshot.email) != email) {
                        if (snapshot.sendingCode) publish(snapshot.copy(sendingCode = false))
                        return@fold
                    }
                    challengeEmail = email
                    verificationId = challenge.verificationId
                    cachedToken = null
                    cachedVerificationToken = null
                    publish(
                        snapshot.copy(
                            sendingCode = false,
                            codeSent = true,
                            verificationCode = "",
                            resendCountdownSeconds = VERIFICATION_RESEND_SECONDS,
                            error = null,
                        ),
                    )
                    startCountdown()
                },
                onFailure = { error ->
                    // 发码期间若用户已切换模式或改动邮箱，丢弃旧请求错误避免污染新状态。
                    if (snapshot.mode != AuthMode.Register || AuthInputRules.normalizeEmail(snapshot.email) != email) {
                        if (snapshot.sendingCode) publish(snapshot.copy(sendingCode = false))
                        return@fold
                    }
                    val reason = when (error) {
                        is AuthActionException -> error.reason
                        else -> AuthFailureReason.ServiceUnavailable
                    }
                    publish(snapshot.copy(sendingCode = false, error = reason))
                },
            )
        }
    }

    /** 提交登录或注册表单。注册时先在本地校验密码强度，避免提前消耗单次验证码。 */
    @KNExportFunction
    fun submit() {
        val old = snapshot
        val store = accountStore ?: return
        // 重新发码期间，旧验证码仍在表单中，不能并行核销旧会话。
        if (!lifetime.isActive || !old.configured || old.submitting || old.sendingCode) return
        if (old.mode == AuthMode.Login) {
            submitLogin(store, old)
        } else {
            submitRegister(store, old)
        }
    }

    private fun submitLogin(store: AccountStore, current: AuthState) {
        val email = AuthInputRules.normalizeEmail(current.email)
        if (!AuthInputRules.isValidEmail(email)) {
            publish(current.copy(error = AuthFailureReason.InvalidEmail))
            return
        }
        if (current.password.isEmpty()) {
            publish(current.copy(error = AuthFailureReason.InvalidCredentials))
            return
        }
        publish(current.copy(submitting = true, error = null))
        scope.launch {
            try {
                val failure = store.signInInteractive(email, current.password)
                publish(snapshot.copy(submitting = false, error = failure))
            } finally {
                if (lifetime.isActive && snapshot.submitting) {
                    publish(snapshot.copy(submitting = false))
                }
            }
        }
    }

    private fun submitRegister(store: AccountStore, current: AuthState) {
        val email = AuthInputRules.normalizeEmail(current.email)
        val code = current.verificationCode.trim()
        val id = verificationId
        val validationError = when {
            !AuthInputRules.isValidEmail(email) -> AuthFailureReason.InvalidEmail
            !current.codeSent || id == null || challengeEmail != email -> AuthFailureReason.InvalidVerificationCode
            !AuthInputRules.isValidVerificationCode(code) -> AuthFailureReason.InvalidVerificationCode
            !AuthInputRules.isRegistrationPasswordValid(current.password) -> AuthFailureReason.WeakPassword
            else -> null
        }
        if (validationError != null) {
            publish(current.copy(error = validationError))
            return
        }
        if (current.nicknameTooLong || !ProfileInputRules.isNicknameValid(current.nickname)) {
            publish(current.copy(nicknameTooLong = true))
            return
        }
        val activeId = checkNotNull(id)
        val tokenKey = Triple(email, activeId, code)
        val reusableToken = cachedVerificationToken.takeIf { cachedToken == tokenKey }
        publish(current.copy(submitting = true, error = null))
        scope.launch {
            try {
                val failure = store.signUpInteractive(
                    email = email,
                    password = current.password,
                    verificationId = activeId,
                    code = code,
                    cachedVerificationToken = reusableToken,
                    nickname = current.nickname,
                    avatarPath = current.avatarPath,
                    onTokenExchanged = { exchanged ->
                        cachedToken = tokenKey
                        cachedVerificationToken = exchanged
                    },
                    onAccountCreated = {
                        if (cachedToken == tokenKey) {
                            cachedToken = null
                            cachedVerificationToken = null
                        }
                    },
                    onAvatarTransferred = {
                        // 在 sessionKey 切换销毁页面前同步标记移交，避免 close() 误删待上传文件。
                        avatarTransferred = true
                    },
                )
                when (failure) {
                    null -> publish(snapshot.copy(submitting = false, error = null))
                    AuthFailureReason.VerificationExpired,
                    AuthFailureReason.InvalidVerificationCode,
                        -> {
                        if (cachedToken == tokenKey) {
                            cachedToken = null
                            cachedVerificationToken = null
                        }
                        publish(snapshot.copy(submitting = false, error = failure))
                    }

                    else -> publish(snapshot.copy(submitting = false, error = failure))
                }
            } finally {
                if (lifetime.isActive && snapshot.submitting) {
                    publish(snapshot.copy(submitting = false))
                }
            }
        }
    }

    /** 释放协程资源；若注册未完成且仍持有临时头像缩略图，在独立 IO 协程中异步清理文件。 */
    @KNExportFunction
    fun close() {
        countdownJob?.cancel()
        sendCodeJob?.cancel()
        if (!avatarTransferred) {
            snapshot.avatarPath?.let(::discardAvatar)
        }
        lifetime.cancel()
    }

    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = scope.launch {
            var remaining = VERIFICATION_RESEND_SECONDS
            while (remaining > 0) {
                delay(1_000)
                remaining--
                publish(snapshot.copy(resendCountdownSeconds = remaining))
            }
        }
    }

    private fun resetChallenge() {
        countdownJob?.cancel()
        challengeEmail = null
        verificationId = null
        cachedToken = null
        cachedVerificationToken = null
    }

    // 使用独立 IO 作用域回收临时头像，避免页面关闭或提交锁定时随 lifetime 取消漏删文件。
    private fun discardAvatar(path: String) {
        CoroutineScope(ioDispatcher).launch {
            try {
                discardCachedAvatar(path)
            } catch (_: Exception) {
            }
        }
    }

    private fun publish(next: AuthState) {
        if (!lifetime.isActive) return
        mutable.value = next
    }

    private fun AuthFailureReason?.withoutReasons(vararg reasons: AuthFailureReason): AuthFailureReason? =
        if (this != null && this in reasons) null else this
}

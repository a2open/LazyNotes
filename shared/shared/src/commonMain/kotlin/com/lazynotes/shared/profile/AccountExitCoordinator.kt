package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountOperation
import com.lazynotes.shared.account.AccountState
import com.lazynotes.shared.account.SessionScope
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 仅保存账号退出流程所需的状态，收起提示不会撤销已确认的注销。 */
internal data class ExitDialogs(
    val signOut: SignOutDialogState? = null,
    val deletion: DeleteAccountDialogState? = null,
    val postponed: Boolean = false,
) {
    // 会话被本流程移除后，仍需向用户反馈本机清理结果。
    val clearingDevice: Boolean
        get() = signOut?.signingOut == true || signOut?.failed == true ||
            deletion?.step == DeleteAccountStep.LocalCleanupRetry
}

/** 由应用级账号协调器持有，主线程调用。页面关闭只丢弃未确认的输入。 */
internal class AccountExitCoordinator(
    private val scope: CoroutineScope,
    private val account: StateFlow<AccountState?>,
    private val service: AccountExitService,
    private val beginSignOut: () -> Deferred<AccountOperation>,
    private val markFrozen: (SessionScope) -> Unit,
) {
    private val mutable = MutableStateFlow(ExitDialogs())
    val dialogs = mutable.asStateFlow()
    private val state get() = mutable.value
    private var job: Job? = null
    private var target: SessionScope? = null
    private var avatarPath: String? = null

    // 凭据和业务数据由不同存储负责，任一方都可能单独失败。仅在本次进程内记录各自的完成情况。
    private var localDataCleared = false
    private var vaultCleared = false

    init {
        account.onEach { next ->
            if (target == null || next?.scope === target) return@onEach
            // 主动退出会先清空会话，此时取消任务会丢失清理结果。换到新会话时则应丢弃旧账号的提示。
            if (next == null && state.clearingDevice) return@onEach
            job?.cancel()
            reset()
        }.launchIn(scope)
    }

    private fun reset() {
        target = null
        avatarPath = null
        localDataCleared = false
        vaultCleared = false
        mutable.value = ExitDialogs()
    }

    fun leavePage() {
        if (state.signOut != null && !state.clearingDevice) reset()
        dismissDeleteAccountDialog()
    }

    fun requestSignOut() {
        if (target != null) return
        target = account.value?.scope ?: return
        mutable.value = ExitDialogs(signOut = SignOutDialogState())
    }

    fun dismissSignOutDialog() {
        if (state.signOut?.canDismiss == true) reset()
    }

    fun confirmSignOut() {
        if (state.signOut?.canDismiss != true) return
        mutable.value = ExitDialogs(signOut = SignOutDialogState(signingOut = true))
        val result = beginSignOut()
        job = scope.launch {
            if (result.await() == AccountOperation.Idle) reset()
            else mutable.value = ExitDialogs(signOut = SignOutDialogState(failed = true))
        }
    }

    fun requestDeleteAccount() {
        if (state.postponed) {
            mutable.value = state.copy(postponed = false)
            return
        }
        if (target != null) return
        val current = account.value ?: return
        target = current.scope
        avatarPath = current.avatarUrl
        mutable.value =
            ExitDialogs(deletion = DeleteAccountDialogState(email = current.email.orEmpty()))
    }

    fun dismissDeleteAccountDialog() {
        val dialog = state.deletion ?: return
        if (!dialog.canDismiss) return
        // 冻结后由服务端断点决定从哪里继续。收起时丢弃验证码，保留重试入口和本机清理进度。
        if (dialog.cleanupStarted) mutable.value =
            state.copy(deletion = dialog.copy(code = ""), postponed = true)
        else reset()
    }

    fun sendDeleteCode() {
        val dialog = state.deletion ?: return
        val session = target ?: return
        if (!dialog.canSendCode) return
        show(dialog.copy(busy = true, error = null))
        job = scope.launch {
            val sent =
                trySuspend { service.sendDeleteVerificationCode(session, dialog.email) }.isSuccess
            if (target !== session) return@launch
            if (sent) show(
                dialog.copy(
                    step = DeleteAccountStep.VerifyEmail,
                    code = "",
                    error = null
                )
            )
            else show(dialog.copy(error = DeleteAccountError.SendCodeFailed))
        }
    }

    fun updateDeleteCode(input: String) {
        val dialog = state.deletion ?: return
        if (dialog.busy || dialog.step != DeleteAccountStep.VerifyEmail) return
        val error = dialog.error.takeUnless {
            it == DeleteAccountError.CodeInvalid || it == DeleteAccountError.CodeExpired
        }
        show(dialog.copy(code = input, error = error))
    }

    private fun show(dialog: DeleteAccountDialogState) {
        mutable.value = ExitDialogs(deletion = dialog)
    }

    fun confirmDeleteAccount(
        clearData: suspend (String) -> Unit,
        discardAvatar: (String) -> Unit,
        ioDispatcher: CoroutineDispatcher,
    ) {
        val dialog = state.deletion ?: return
        val session = target ?: return
        if (!dialog.canConfirmDelete) return
        show(dialog.copy(busy = true, error = null))
        job = scope.launch {
            if (dialog.step != DeleteAccountStep.LocalCleanupRetry && !deleteRemote(
                    session,
                    dialog
                )
            ) return@launch
            // 远端已完成，身份可能已删除。移除本机会话前先切换阶段，让后续重试只访问本机存储。
            val local =
                dialog.copy(step = DeleteAccountStep.LocalCleanupRetry, code = "", error = null)
            show(local.copy(busy = true))

            // 即便业务库清理失败，也立即停用本机身份。重试只执行尚未成功的本机步骤。
            if (!vaultCleared) vaultCleared = beginSignOut().await() == AccountOperation.Idle
            if (!localDataCleared) {
                // 头像是可丢弃的缓存，删除失败不应让用户反复重试已经完成的业务数据清理。
                avatarPath?.let { path ->
                    withContext(ioDispatcher) {
                        trySuspend {
                            discardAvatar(path)
                        }
                    }
                }
                avatarPath = null
                localDataCleared = trySuspend { clearData(session.userId) }.isSuccess
            }
            if (localDataCleared && vaultCleared) reset()
            else show(local.copy(error = DeleteAccountError.LocalCleanupFailed))
        }
    }

    private suspend fun deleteRemote(
        session: SessionScope,
        dialog: DeleteAccountDialogState
    ): Boolean {
        val result = trySuspend {
            service.deleteAccount(
                session,
                dialog.code.trim(),
                dialog.step == DeleteAccountStep.RetryCleanup
            )
        }.getOrDefault(DeleteRemoteOutcome.Unavailable)
        if (account.value?.scope !== session) return false
        when (result) {
            DeleteRemoteOutcome.Completed -> return true
            DeleteRemoteOutcome.InvalidCode -> show(dialog.copy(error = DeleteAccountError.CodeInvalid))
            DeleteRemoteOutcome.ExpiredCode -> show(dialog.copy(error = DeleteAccountError.CodeExpired))
            DeleteRemoteOutcome.Unavailable -> show(dialog.copy(error = DeleteAccountError.RemoteFailed))
            DeleteRemoteOutcome.CleanupInterrupted -> {
                markFrozen(session)
                show(
                    dialog.copy(
                        step = DeleteAccountStep.RetryCleanup,
                        error = DeleteAccountError.CleanupInterrupted
                    )
                )
            }
        }
        return false
    }
}

package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseHttpException
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 改密弹窗状态，不保存密码、验证码或令牌。 */
@KNExportClass(exportAll = true)
data class ChangePasswordState(
    /** 请求中禁止重复提交。 */
    val busy: Boolean = false,
    /** 邮箱发码成功后才允许提交。 */
    val sent: Boolean = false,
    /** 服务端已确认修改。 */
    val completed: Boolean = false,
    /** 可展示的提示，不包含服务端原文。 */
    val message: String = "",
)

/** 单次弹窗持有，主线程调用，关闭时取消在途请求。 */
@KNExportClass
class ChangePasswordStore internal constructor(
    parent: CoroutineScope,
    private val service: AccountSecurity,
    private val owner: SessionScope?,
) {
    private val mutable = MutableStateFlow(ChangePasswordState())
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])

    /** 请求和鸿蒙订阅随本次弹窗共同释放。 */
    internal val scope = CoroutineScope(parent.coroutineContext + lifetime)

    /** 仅当前弹窗观察此状态。 */
    val state: StateFlow<ChangePasswordState> = mutable.asStateFlow()

    /** 向当前账号绑定邮箱发码。 */
    @KNExportFunction
    fun sendCode() = execute(false) { service.sendPasswordCode(it) }

    /** 校验当前输入并提交，保留密码中的空格。 */
    @KNExportFunction
    fun submit(old: String, password: String, confirmation: String, code: String) {
        val current = mutable.value
        if (!scope.isActive || current.busy || current.completed) return
        val error = when {
            !current.sent -> "请先获取邮箱验证码"
            old.isEmpty() -> "请输入当前密码"
            old == password -> "新密码不能与当前密码相同"
            !AuthInputRules.isRegistrationPasswordValid(password) -> "新密码需 8–60 位，至少包含大小写字母、数字、符号中的两类"
            password != confirmation -> "两次输入的新密码不一致"
            !AuthInputRules.isValidVerificationCode(code) -> "请输入有效的邮箱验证码"
            else -> null
        }
        if (error != null) mutable.value = current.copy(message = error)
        else execute(true) { service.changePassword(it, old, password, code) }
    }

    private fun execute(submitting: Boolean, action: suspend (SessionScope) -> Unit) {
        val current = mutable.value
        if (!scope.isActive || current.busy || current.completed) return
        mutable.value = current.copy(busy = true, message = "")
        scope.launch {
            val result = trySuspend { action(checkNotNull(owner)) }
            val error = result.exceptionOrNull()
            val message = when {
                error == null -> if (submitting) "密码已修改" else "验证码已发送至绑定邮箱"
                error is CloudBaseHttpException && error.statusCode == 429 -> "操作频繁，请稍后再试"
                error is CloudBaseHttpException && error.statusCode == 400 -> "请检查当前密码、密码强度和验证码"
                error is CloudBaseHttpException && error.statusCode == 401 -> "请重新登录后再试"
                submitting -> "未确认修改结果，请检查网络和登录状态"
                else -> "发送失败，请检查网络和登录状态"
            }
            mutable.value = ChangePasswordState(
                sent = current.sent || result.isSuccess,
                completed = submitting && result.isSuccess,
                message = message,
            )
        }
    }

    /** 离开弹窗时释放请求。 */
    @KNExportFunction
    fun close() {
        lifetime.cancel()
    }
}

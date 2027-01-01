package com.lazynotes.shared.account

import com.lazynotes.shared.profile.ProfileInputRules
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField

/**
 * 登录与注册页面的不可变状态快照，仅由 [AuthStore] 或 [AuthPreviewFixtures] 构建。
 * @property mode 当前处于登录还是注册模式。
 * @property email 邮箱输入内容。
 * @property password 密码输入内容；切回另一种模式时自动清空。
 * @property verificationCode 注册模式下用户填写的邮箱验证码。
 * @property nickname 注册模式下可选填写的自定义昵称，留空表示跳过并使用默认值。
 * @property avatarPath 注册模式下可选选择的本地头像缩略图路径，未选时为空。
 * @property sendingCode 是否正在请求发送邮箱验证码。
 * @property resendCountdownSeconds 再次发送验证码的剩余秒数，大于 0 时禁用重发。
 * @property codeSent 当前邮箱是否已成功发出注册验证码。
 * @property submitting 是否正在执行登录或注册提交。
 * @property configured 当前构建是否已配置有效的云端环境。
 * @property error 最近一次校验或远端调用的可分类错误，无错误时为 null。
 * @property nicknameTooLong 注册可选昵称是否超出字数上限。
 */
@KNExportClass
@ConsistentCopyVisibility
data class AuthState internal constructor(
    @KNExportField
    val mode: AuthMode = AuthMode.Login,
    @KNExportField
    val email: String = "",
    @KNExportField
    val password: String = "",
    @KNExportField
    val verificationCode: String = "",
    @KNExportField
    val nickname: String = "",
    @KNExportField
    val avatarPath: String? = null,
    val sendingCode: Boolean = false,
    val resendCountdownSeconds: Int = 0,
    val codeSent: Boolean = false,
    @KNExportField
    val submitting: Boolean = false,
    val configured: Boolean = true,
    @KNExportField
    val error: AuthFailureReason? = null,
    @KNExportField
    val nicknameTooLong: Boolean = false,
) {
    /** 页面导航栏标题。 */
    @KNExportField
    val title: String get() = if (mode == AuthMode.Login) "登录" else "创建账号"

    /** 主提交按钮文案。 */
    @KNExportField
    val submitLabel: String
        get() = when {
            submitting && mode == AuthMode.Login -> "登录中…"
            submitting -> "注册中…"
            mode == AuthMode.Login -> "登录"
            else -> "完成注册"
        }

    /** 发送验证码按钮文案。 */
    @KNExportField
    val sendCodeLabel: String
        get() = when {
            sendingCode -> "发送中…"
            resendCountdownSeconds > 0 -> "${resendCountdownSeconds}s 后重发"
            codeSent -> "重新发送"
            else -> "获取验证码"
        }

    /** 表单输入框是否允许编辑。 */
    @KNExportField
    val inputsEnabled: Boolean get() = configured && !submitting

    /** 当前是否允许点击发送验证码按钮。 */
    @KNExportField
    val canSendCode: Boolean
        get() = configured && mode == AuthMode.Register && !submitting && !sendingCode &&
            resendCountdownSeconds == 0 && AuthInputRules.isValidEmail(email)

    /** 当前是否允许点击登录或注册主按钮。 */
    @KNExportField
    val canSubmit: Boolean
        get() = when {
            !configured || submitting || sendingCode -> false
            mode == AuthMode.Login -> AuthInputRules.isValidEmail(email) && password.isNotEmpty()
            else -> AuthInputRules.isValidEmail(email) &&
                codeSent &&
                AuthInputRules.isValidVerificationCode(verificationCode) &&
                password.isNotEmpty() &&
                !nicknameTooLong &&
                ProfileInputRules.isNicknameValid(nickname)
        }
}

package com.lazynotes.shared.account

import org.cpf.kotlin.akinterop.annotation.KNExportClass

/** 认证页面模式：邮箱密码登录或邮箱验证注册。 */
@KNExportClass(exportAll = true)
enum class AuthMode {
    /** 使用邮箱与密码登录已有账号。 */
    Login,

    /** 通过邮箱验证码验证后设置密码创建新账号。 */
    Register,
}

/** 认证表单与远端调用的可分类失败原因，由各端映射为可读中文提示。 */
@KNExportClass(exportAll = true)
enum class AuthFailureReason {
    /** 邮箱格式无效。 */
    InvalidEmail,

    /** 邮箱或密码不正确。 */
    InvalidCredentials,

    /** 该邮箱已注册，请直接登录。 */
    EmailAlreadyRegistered,

    /** 邮箱验证码格式或内容不正确。 */
    InvalidVerificationCode,

    /** 邮箱验证码或验证凭据已过期，需重新获取。 */
    VerificationExpired,

    /** 注册密码不满足长度或字符复杂度要求。 */
    WeakPassword,

    /** 请求过于频繁或触发安全限制，请稍后重试。 */
    RateLimited,

    /** 账号已被冻结、删除或状态异常，无法继续使用。 */
    AccountRejected,

    /** 本机安全存储暂不可读写（如设备未解锁）。 */
    StorageError,

    /** 网络或云端服务暂时不可用。 */
    ServiceUnavailable,
}

/** 登录与注册共用的输入规范化及前端校验规则，不替代服务端校验。 */
object AuthInputRules {
    /** 注册密码最短字符数。 */
    const val PASSWORD_MIN_LENGTH = 8

    /** 注册密码最长字符数，对齐 CloudBase `SignUpRequest.Password` 的 60 位上限。 */
    const val PASSWORD_MAX_LENGTH = 60

    /** 规范化邮箱输入：去除首尾空白。 */
    fun normalizeEmail(input: String): String = input.trim()

    /** 校验邮箱基本格式（去首尾空白后长度 1～254 且含 `@` 与域名后缀）。 */
    fun isValidEmail(input: String): Boolean {
        val email = normalizeEmail(input)
        return email.length in 1..254 && EMAIL_PATTERN.matches(email)
    }

    /** 校验邮箱验证码格式：去除首尾空白后为 4～8 位纯数字。 */
    fun isValidVerificationCode(input: String): Boolean {
        val code = input.trim()
        return code.length in 4..8 && code.all { it in '0'..'9' }
    }

    /**
     * 校验注册密码复杂度：长度 8～60 位，非空白且不含控制字符，
     * 并在大写字母、小写字母、数字和其他符号四类中至少包含两类。
     */
    fun isRegistrationPasswordValid(password: String): Boolean {
        if (password.length !in PASSWORD_MIN_LENGTH..PASSWORD_MAX_LENGTH) return false
        if (password.any { it.isISOControl() } || password.isBlank()) return false
        var categories = 0
        if (password.any { it in 'A'..'Z' }) categories++
        if (password.any { it in 'a'..'z' }) categories++
        if (password.any { it in '0'..'9' }) categories++
        if (password.any { !it.isLetterOrDigit() }) categories++
        return categories >= 2
    }

    private val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
}

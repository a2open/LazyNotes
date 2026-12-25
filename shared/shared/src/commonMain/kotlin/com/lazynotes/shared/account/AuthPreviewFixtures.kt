package com.lazynotes.shared.account

/**
 * 登录、注册与游客笔记合并弹窗的纯内存预览 fixtures，供双端 Preview 复用，不触碰数据库或网络。
 */
object AuthPreviewFixtures {
    /** 空登录表单。 */
    fun loginEmpty(): AuthState = AuthState(mode = AuthMode.Login)

    /** 已填好邮箱与密码的登录表单。 */
    fun loginFilled(): AuthState = AuthState(
        mode = AuthMode.Login,
        email = "xiaoman@example.com",
        password = "DemoPassword123",
    )

    /** 账号或密码错误的登录态。 */
    fun loginInvalidCredentials(): AuthState = AuthState(
        mode = AuthMode.Login,
        email = "xiaoman@example.com",
        password = "wrong",
        error = AuthFailureReason.InvalidCredentials,
    )

    /** 空注册表单。 */
    fun registerEmpty(): AuthState = AuthState(mode = AuthMode.Register)

    /** 已发出验证码并进入倒计时的注册表单。 */
    fun registerCodeSent(): AuthState = AuthState(
        mode = AuthMode.Register,
        email = "xiaoman@example.com",
        verificationCode = "123456",
        password = "DemoPassword123",
        nickname = "小满",
        codeSent = true,
        resendCountdownSeconds = 45,
    )

    /** 注册可选昵称超限态。 */
    fun registerNicknameTooLong(): AuthState = AuthState(
        mode = AuthMode.Register,
        email = "xiaoman@example.com",
        verificationCode = "123456",
        password = "DemoPassword123",
        nickname = "一二三四五六七八九十一二三四五六七八九十一二三四五六",
        codeSent = true,
        nicknameTooLong = true,
    )

    /** 登录后首次发现游客笔记，等待确认合并。 */
    fun guestMergeConfirm(): GuestMergeDialogState = GuestMergeDialogState(
        email = "xiaoman@example.com",
        noteCount = 20,
    )

    /** 预览后游客笔记变化，需按最新数量重新确认。 */
    fun guestMergeReviewRequired(): GuestMergeDialogState = GuestMergeDialogState(
        email = "xiaoman@example.com",
        noteCount = 22,
        reviewRequired = true,
    )

    /** 合并写入失败，提示重试。 */
    fun guestMergeFailed(): GuestMergeDialogState = GuestMergeDialogState(
        email = "xiaoman@example.com",
        noteCount = 20,
        failed = true,
    )
}

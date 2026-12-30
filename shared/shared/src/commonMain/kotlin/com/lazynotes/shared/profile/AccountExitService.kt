package com.lazynotes.shared.profile

import com.lazynotes.shared.account.SessionScope

/** 服务端注销接口的分类结果，由共享层精确映射为可恢复、断点重试或本地收尾状态。 */
internal sealed interface DeleteRemoteOutcome {
    /** 服务端已依次完成冻结、业务数据清理、私有头像清理与身份删除。 */
    data object Completed : DeleteRemoteOutcome

    /** 邮箱验证码错误或为空，未写入冻结记录，账号保持可恢复。 */
    data object InvalidCode : DeleteRemoteOutcome

    /** 邮箱验证码已过期，未写入冻结记录，需重新获取。 */
    data object ExpiredCode : DeleteRemoteOutcome

    /** 服务端已冻结账号但后续清理中断，可续跑剩余清理而无需重复验证。 */
    data object CleanupInterrupted : DeleteRemoteOutcome

    /** 网络或服务故障导致结果未知。响应可能在冻结后丢失，重试时由服务端核对断点。 */
    data object Unavailable : DeleteRemoteOutcome
}

/** 账号注销远端发码与执行契约，隔离 CloudBase 邮箱认证与 `deleteAccountData` 云函数调用。 */
internal interface AccountExitService {
    /** 向当前已登录账号的邮箱发送注销二次确认验证码。 */
    suspend fun sendDeleteVerificationCode(owner: SessionScope, email: String)

    /**
     * [resumingCleanup] 表示客户端已收到冻结确认，此时验证码可以为空。服务端仍以持久化断点为准。
     */
    suspend fun deleteAccount(
        owner: SessionScope,
        verificationCode: String,
        resumingCleanup: Boolean,
    ): DeleteRemoteOutcome
}

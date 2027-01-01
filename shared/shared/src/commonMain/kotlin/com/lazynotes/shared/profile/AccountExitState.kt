package com.lazynotes.shared.profile

import org.cpf.kotlin.akinterop.annotation.KNExportClass

/**
 * 退出登录二次确认弹窗状态：退出仅离开当前账号并返回游客空间，不删除云端与未同步数据。
 * @property signingOut 是否正在清理本机恢复凭据。
 * @property failed 本机安全存储清理是否失败（如设备锁定），为 true 时允许重试。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class SignOutDialogState internal constructor(
    val signingOut: Boolean = false,
    val failed: Boolean = false,
) {
    /** 清理凭据期间锁定关闭，避免重复并发操作。 */
    val canDismiss: Boolean get() = !signingOut
}

/** 注销账号流程阶段；使用枚举确保 Kotlin 与 SKIE 均可穷尽匹配。 */
@KNExportClass(exportAll = true)
enum class DeleteAccountStep {
    /** 说明不可逆影响，请求向当前邮箱发送二次确认验证码。 */
    ConfirmImpact,

    /** 已发送验证码，等待用户输入并确认永久注销。 */
    VerifyEmail,

    /** 服务端已写入冻结记录但清理中途失败，可跳过验证直接续跑剩余清理。 */
    RetryCleanup,

    /** 远端已注销，正在清理本机数据和凭据或等待重试。此阶段允许当前会话为空。 */
    LocalCleanupRetry,
}

/** 注销账号过程中可提示或可重试的错误类型。 */
@KNExportClass(exportAll = true)
enum class DeleteAccountError {
    SendCodeFailed,
    CodeInvalid,
    CodeExpired,
    RemoteFailed,
    CleanupInterrupted,
    LocalCleanupFailed,
}

/**
 * 注销账号二次确认与邮箱复核弹层状态。
 * 验证码错误、过期或远端失败均保留弹层与可恢复状态；清理中断保留断点供重试。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class DeleteAccountDialogState internal constructor(
    val email: String,
    val step: DeleteAccountStep = DeleteAccountStep.ConfirmImpact,
    val code: String = "",
    val busy: Boolean = false,
    val error: DeleteAccountError? = null,
) {
    /** 已冻结后只能暂时收起提示，不能撤销注销。 */
    val cleanupStarted: Boolean
        get() = step == DeleteAccountStep.RetryCleanup || step == DeleteAccountStep.LocalCleanupRetry

    /** 请求或清理进行中禁止关闭弹层。 */
    val canDismiss: Boolean get() = !busy

    /** 仅在说明阶段或验证码输入阶段允许发送/重发验证码。 */
    val canSendCode: Boolean
        get() = !busy && (step == DeleteAccountStep.ConfirmImpact || step == DeleteAccountStep.VerifyEmail)

    /** 仅在验证码非空或进入重试清理阶段时允许点击主确认按钮。 */
    val canConfirmDelete: Boolean
        get() = !busy && when (step) {
            DeleteAccountStep.ConfirmImpact -> false
            DeleteAccountStep.VerifyEmail -> code.trim().isNotEmpty()
            DeleteAccountStep.RetryCleanup, DeleteAccountStep.LocalCleanupRetry -> true
        }
}

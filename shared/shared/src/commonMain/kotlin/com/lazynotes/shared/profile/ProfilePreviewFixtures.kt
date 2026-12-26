package com.lazynotes.shared.profile

/** 个人主页纯内存虚构状态，供双端 Preview 与组件测试复用，不打开真实数据库。 */
object ProfilePreviewFixtures {
    /** 游客态：显示「懒人」与本地记录说明。 */
    fun guest(): ProfileState = ProfileState(
        stats = ProfileStats(noteCount = 3, tagCount = 2, loading = false),
    )

    /** 已登录但跳过或清空昵称：首页标题「懒人笔记」，个人主页「懒人」。 */
    fun signedInDefaultNickname(): ProfileState = ProfileState(
        identity = ProfileIdentity(
            signedIn = true,
            email = "xiaoman@example.com",
            customNickname = null,
        ),
        stats = ProfileStats(noteCount = 24, tagCount = 6, loading = false),
    )

    /** 已登录并保存自定义昵称「小满」。 */
    fun signedInNamed(): ProfileState = ProfileState(
        identity = ProfileIdentity(
            signedIn = true,
            email = "xiaoman@example.com",
            customNickname = "小满",
        ),
        stats = ProfileStats(noteCount = 24, tagCount = 6, loading = false),
    )

    /** 已登录并主动填写「懒人」：两处均展示「懒人」，设置行显示「懒人」而非「未设置」。 */
    fun signedInLiteralDefault(): ProfileState = ProfileState(
        identity = ProfileIdentity(
            signedIn = true,
            email = "xiaoman@example.com",
            customNickname = "懒人",
        ),
        stats = ProfileStats(noteCount = 12, tagCount = 4, loading = false),
    )

    /** 永久拒绝提示使用虚构账号，不连接云端。 */
    fun syncRejected(conflict: Boolean): ProfileState = signedInNamed().copy(
        syncStatus = if (conflict) ProfileSyncStatus.Conflict else ProfileSyncStatus.ContentRejected,
    )

    /** 同步失败与头像替换失败并存：保留旧头像地址并展示错误说明。 */
    fun syncFailedWithAvatarError(): ProfileState = ProfileState(
        identity = ProfileIdentity(
            signedIn = true,
            email = "xiaoman@example.com",
            customNickname = "小满",
            avatarPath = "avatar://cached-old",
        ),
        stats = ProfileStats(noteCount = 24, tagCount = 6, loading = false),
        syncStatus = ProfileSyncStatus.Failed,
        error = ProfileError.AvatarUploadFailed,
    )

    /** 正在打开昵称编辑弹层。 */
    fun editingNickname(): ProfileState = signedInNamed().copy(
        nicknameDraft = "小满",
    )

    /** 昵称输入超限态。 */
    fun editingNicknameTooLong(): ProfileState = signedInNamed().copy(
        nicknameDraft = "字".repeat(NICKNAME_LIMIT + 2),
        error = ProfileError.NicknameTooLong,
    )

    /** 统计读取失败态。 */
    fun statsReadFailed(): ProfileState = ProfileState(
        stats = ProfileStats(loading = false, readFailed = true),
        error = ProfileError.StatsReadFailed,
    )

    /** 退出登录二次确认态。 */
    fun confirmingSignOut(): ProfileState = signedInNamed().copy(
        signOutDialog = SignOutDialogState(),
    )

    /** 退出登录本机清理失败重试态。 */
    fun signOutFailed(): ProfileState = signedInNamed().copy(
        signOutDialog = SignOutDialogState(failed = true),
    )

    /** 注销账号第一步：说明不可逆影响。 */
    fun deleteAccountImpact(): ProfileState = signedInNamed().copy(
        deleteAccountDialog = DeleteAccountDialogState(
            email = "xiaoman@example.com",
            step = DeleteAccountStep.ConfirmImpact,
        ),
    )

    /** 注销账号第二步：输入邮箱验证码。 */
    fun deleteAccountVerifyCode(): ProfileState = signedInNamed().copy(
        deleteAccountDialog = DeleteAccountDialogState(
            email = "xiaoman@example.com",
            step = DeleteAccountStep.VerifyEmail,
            code = "123456",
        ),
    )

    /** 注销账号验证码已过期提示态。 */
    fun deleteAccountCodeExpired(): ProfileState = signedInNamed().copy(
        deleteAccountDialog = DeleteAccountDialogState(
            email = "xiaoman@example.com",
            step = DeleteAccountStep.VerifyEmail,
            code = "000000",
            error = DeleteAccountError.CodeExpired,
        ),
    )

    /** 注销账号服务端清理中断重试态。 */
    fun deleteAccountCleanupInterrupted(): ProfileState = signedInNamed().copy(
        accountActive = false,
        syncStatus = ProfileSyncStatus.ReauthenticationRequired,
        deleteAccountDialog = DeleteAccountDialogState(
            email = "xiaoman@example.com",
            step = DeleteAccountStep.RetryCleanup,
            error = DeleteAccountError.CleanupInterrupted,
        ),
    )

    /** 暂时收起本机清理提示后，游客态仍可继续清理。 */
    fun deletionPostponed(): ProfileState = guest().copy(deletionPostponed = true)

    /** 会话已被服务端拒绝，展示重新登录入口。 */
    fun reauthenticationRequired(): ProfileState = signedInNamed().copy(
        accountActive = false,
        syncStatus = ProfileSyncStatus.ReauthenticationRequired,
    )

    /** 已登录但处于离线待核验态：资料页可读但禁用编辑。 */
    fun offlineSignedIn(): ProfileState = signedInNamed().copy(
        accountActive = false,
        syncStatus = ProfileSyncStatus.Offline,
    )

    /** 头像上传中状态。 */
    fun uploadingAvatar(): ProfileState = signedInNamed().copy(
        uploadingAvatar = true,
    )
}

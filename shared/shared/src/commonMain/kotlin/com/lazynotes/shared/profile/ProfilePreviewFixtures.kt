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
        failedSyncCount = 2,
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
}

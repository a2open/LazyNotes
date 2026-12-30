package com.lazynotes.shared.profile

/**
 * 个人资料远端/模拟读写契约，隔离 CloudBase 资料与对象存储实现，供 [ProfileStore] 与 [com.lazynotes.shared.account.AccountStore] 调用。
 * 失败时必须抛出异常，由调用方保留旧昵称与旧头像。
 */
internal interface ProfileService {
    /** 拉取云端已保存的个人资料；未接通真实云端服务时返回 null，不覆盖当前内存状态。 */
    suspend fun fetchProfile(userId: String): RemoteProfile? = null

    /** 保存自定义昵称；[nickname] 为 null 表示清空并恢复默认标题与称呼。返回服务端确认后的值。 */
    suspend fun saveNickname(userId: String, nickname: String?): String?

    /**
     * 上传并替换头像。
     * 必须先确保新头像写入并关联成功后再清理 [previousAvatarUrl]；
     * 若上传或更新资料失败，抛出异常且不得破坏旧头像。
     */
    suspend fun replaceAvatar(
        userId: String,
        sourcePath: String,
        previousAvatarUrl: String?
    ): String
}

/** 云端资料中的头像解析结果：区分明确无头像、远端地址就绪与本次签发不可用。 */
internal sealed interface RemoteAvatar {
    data object None : RemoteAvatar
    data class Ready(val url: String) : RemoteAvatar
    data object Unavailable : RemoteAvatar
}

/** 从云端回读的个人资料快照。 */
internal data class RemoteProfile(
    val nickname: String?,
    val avatar: RemoteAvatar,
)

/** 阶段 02 未接通真实云端资料表前的默认本地服务，便于在无网络依赖下演练页面流程。 */
internal object SimulatedProfileService : ProfileService {
    override suspend fun saveNickname(userId: String, nickname: String?): String? =
        ProfileInputRules.normalizeNickname(nickname)

    override suspend fun replaceAvatar(
        userId: String,
        sourcePath: String,
        previousAvatarUrl: String?
    ): String {
        val cleaned = sourcePath.trim()
        require(cleaned.isNotEmpty()) { "头像来源不能为空" }
        return cleaned
    }
}

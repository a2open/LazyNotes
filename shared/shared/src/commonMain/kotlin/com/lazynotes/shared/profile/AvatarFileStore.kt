package com.lazynotes.shared.profile

/**
 * 平台待上传头像本地临时文件读写与清理契约，隔离 Android/iOS 文件系统差异。
 * 远端头像的下载与磁盘缓存交由双端图片库（Coil / Nuke）按 `avatarFileID` 统一管理。
 * 所有读写方法仅在后台 IO 线程调用。
 */
internal interface AvatarFileStore {
    /** 读取待上传的本地头像字节，超过 [maxBytes] 或文件不存在时抛出异常。 */
    fun readBytes(path: String, maxBytes: Int): ByteArray

    /** 仅删除位于应用私有临时头像缓存目录下的文件，安全忽略外部路径与网络 URL。 */
    fun discard(path: String)
}

/** 仅用于测试或无文件环境的安全空实现。 */
internal object NoOpAvatarFileStore : AvatarFileStore {
    override fun readBytes(path: String, maxBytes: Int): ByteArray =
        throw IllegalStateException("Avatar file store not configured")

    override fun discard(path: String) = Unit
}

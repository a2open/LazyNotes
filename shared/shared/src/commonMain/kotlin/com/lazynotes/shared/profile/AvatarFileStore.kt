package com.lazynotes.shared.profile

/**
 * 平台头像本地文件读写与缓存契约，隔离 Android/iOS 文件系统差异。
 * 所有读写方法仅在后台 IO 线程调用。
 */
internal interface AvatarFileStore {
    /** 读取待上传的本地头像字节，超过 [maxBytes] 或文件不存在时抛出异常。 */
    fun readBytes(path: String, maxBytes: Int): ByteArray

    /** 查找已按账号与云存储标识缓存的本地头像路径，未命中返回 null。 */
    fun findCached(userId: String, fileId: String): String?

    /** 原子写入下载或刚上传成功的头像到本地缓存目录，返回绝对路径。 */
    fun saveCached(userId: String, fileId: String, bytes: ByteArray): String

    /** 仅删除位于应用私有头像缓存目录下的文件，避免误删外部文件。 */
    fun discard(path: String)
}

/** 仅用于测试或无文件环境的安全空实现。 */
internal object NoOpAvatarFileStore : AvatarFileStore {
    override fun readBytes(path: String, maxBytes: Int): ByteArray =
        throw IllegalStateException("Avatar file store not configured")

    override fun findCached(userId: String, fileId: String): String? = null

    override fun saveCached(userId: String, fileId: String, bytes: ByteArray): String =
        throw IllegalStateException("Avatar file store not configured")

    override fun discard(path: String) = Unit
}

/** 按账号和云存储 fileID 生成稳定的短缓存文件名，避免同一头像重复下载或跨账号撞名。 */
internal fun cachedAvatarFileName(userId: String, fileId: String): String {
    var hash1 = -0x340d631b7bdddcdbL
    var hash2 = 0x100000001b3L
    val raw = "$userId|$fileId".encodeToByteArray()
    for (byte in raw) {
        val unsigned = byte.toLong() and 0xffL
        hash1 = (hash1 xor unsigned) * 0x100000001b3L
        hash2 = (hash2 * 31L) xor (unsigned + 0x9e3779b9L)
    }
    val ext = if (fileId.endsWith(".png", ignoreCase = true)) "png" else "jpg"
    return "remote_${toHex16(hash1)}${toHex16(hash2)}.$ext"
}

private fun toHex16(value: Long): String {
    val digits = "0123456789abcdef"
    return CharArray(16) { index ->
        val shift = (15 - index) * 4
        digits[((value ushr shift) and 0xfL).toInt()]
    }.concatToString()
}

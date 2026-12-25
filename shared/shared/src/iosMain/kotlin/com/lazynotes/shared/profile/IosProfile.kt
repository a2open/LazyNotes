@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.clearAccountNotes
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

/** 仅删除位于应用私有 `Caches/avatars` 目录下的临时或缓存头像，避免误删外部文件。 */
internal fun deleteIosCachedAvatarFile(path: String) {
    val files = NSFileManager.defaultManager
    val cache = files.URLForDirectory(NSCachesDirectory, NSUserDomainMask, null, false, null)
    val file = NSURL.fileURLWithPath(path)
    if (file.URLByDeletingLastPathComponent?.path == cache?.URLByAppendingPathComponent("avatars")?.path) {
        files.removeItemAtURL(file, null)
    }
}

/** iOS 头像本地文件读写与按 `avatarFileID` 索引的缓存实现。 */
internal object IosAvatarFileStore : AvatarFileStore {
    private fun avatarsDirPath(create: Boolean): String? {
        val files = NSFileManager.defaultManager
        val root = files.URLForDirectory(NSCachesDirectory, NSUserDomainMask, null, create, null)?.path
            ?: return null
        val directory = "$root/avatars"
        if (create) {
            check(files.createDirectoryAtPath(directory, true, null, null)) { "无法创建头像缓存目录" }
        }
        return directory
    }

    private fun fileSizeBytes(path: String): ULong? {
        val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, null) ?: return null
        return (attrs[NSFileSize] as? NSNumber)?.unsignedLongLongValue
    }

    override fun readBytes(path: String, maxBytes: Int): ByteArray {
        val size = checkNotNull(fileSizeBytes(path)) { "头像文件不存在" }
        require(size in 1UL..maxBytes.toULong()) { "头像文件大小超出限制" }
        val data = checkNotNull(NSData.dataWithContentsOfFile(path)) { "头像文件不存在" }
        require(data.length in 1UL..maxBytes.toULong()) { "头像文件大小超出限制" }
        val bytes = ByteArray(data.length.toInt())
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), data.bytes, data.length)
        }
        return bytes
    }

    override fun findCached(userId: String, fileId: String): String? {
        val dir = avatarsDirPath(create = false) ?: return null
        val path = "$dir/${cachedAvatarFileName(userId, fileId)}"
        val size = fileSizeBytes(path) ?: return null
        return path.takeIf { size > 0UL }
    }

    override fun saveCached(userId: String, fileId: String, bytes: ByteArray): String {
        val dir = checkNotNull(avatarsDirPath(create = true)) { "无法获取 Caches 目录" }
        val path = "$dir/${cachedAvatarFileName(userId, fileId)}"
        val data = bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
        check(data.writeToFile(path, atomically = true)) { "无法写入头像缓存" }
        return path
    }

    override fun discard(path: String) = deleteIosCachedAvatarFile(path)
}

/** Swift 个人主页及子页入口，主执行器创建，页面释放时关闭。 */
object IosProfile {
    /**
     * 创建个人主页或子页状态机；[accountStore] 为空时按游客模式运行。
     *
     * @param observeStats 是否订阅本地笔记与标签统计；子页面传 false 避免重复查询。
     * @param observeExitDialogs 是否订阅退出登录与注销弹层；纯资料页传 false。
     */
    fun create(
        accountStore: AccountStore? = null,
        observeStats: Boolean = true,
        observeExitDialogs: Boolean = true,
        onRequestSync: () -> Unit = { accountStore?.requestSync() },
    ): ProfileStore {
        val space = accountStore?.state?.value.noteSpace()
        return ProfileStore(
            parent = CoroutineScope(Dispatchers.Main.immediate),
            statsRepository = { notesRepository(space) },
            session = accountStore?.session,
            service = accountStore?.profileService ?: SimulatedProfileService,
            exitCoordinator = accountStore?.exits.takeIf { observeExitDialogs },
            onClearLocalAccountData = ::clearAccountNotes,
            discardCachedAvatar = ::deleteIosCachedAvatarFile,
            onRequestSync = onRequestSync,
            subscribeStats = observeStats,
        )
    }
}

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.clearAccountNotes
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import com.lazynotes.shared.nsDataToByteArray
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile

private fun isRemoteUrl(path: String): Boolean =
    path.startsWith("https://", ignoreCase = true) || path.startsWith("http://", ignoreCase = true)

/** 仅删除位于应用私有临时头像缓存目录下的文件，安全忽略外部文件与网络 URL。 */
internal fun deleteIosCachedAvatarFile(path: String) {
    if (path.isBlank() || isRemoteUrl(path)) return
    val files = NSFileManager.defaultManager
    val file = NSURL.fileURLWithPath(path).URLByStandardizingPath ?: return
    val parentPath = file.URLByDeletingLastPathComponent?.path ?: return
    val tempDir = files.URLForDirectory(NSCachesDirectory, NSUserDomainMask, null, false, null)
        ?.URLByAppendingPathComponent("avatars")
        ?.URLByStandardizingPath
        ?.path
    if (parentPath == tempDir) {
        files.removeItemAtURL(file, null)
    }
}

/**
 * iOS 待上传头像临时文件读写与清理实现。
 * 远端头像的下载与磁盘缓存交由 Nuke 负责。
 */
internal object IosAvatarFileStore : AvatarFileStore {
    private fun fileSizeBytes(path: String): ULong? {
        val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, null) ?: return null
        return (attrs[NSFileSize] as? NSNumber)?.unsignedLongLongValue
    }

    override fun readBytes(path: String, maxBytes: Int): ByteArray {
        val size = checkNotNull(fileSizeBytes(path)) { "头像文件不存在" }
        require(size in 1UL..maxBytes.toULong()) { "头像文件大小超出限制" }
        val data = checkNotNull(NSData.dataWithContentsOfFile(path)) { "头像文件不存在" }
        return requireNotNull(nsDataToByteArray(data, maxBytes)) { "头像文件大小超出限制" }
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

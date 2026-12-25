@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.clearAccountNotes
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSURL

/** 仅删除位于应用私有 `Caches/avatars` 目录下的临时缩略图，避免误删外部文件。 */
internal fun deleteIosCachedAvatarFile(path: String) {
    val files = NSFileManager.defaultManager
    val cache = files.URLForDirectory(NSCachesDirectory, NSUserDomainMask, null, false, null)
    val file = NSURL.fileURLWithPath(path)
    if (file.URLByDeletingLastPathComponent?.path == cache?.URLByAppendingPathComponent("avatars")?.path) {
        files.removeItemAtURL(file, null)
    }
}

/** Swift 个人主页入口，主执行器创建，页面释放时关闭。 */
object IosProfile {
    /** 创建个人主页状态机；[accountStore] 为空时按游客模式订阅当前空间统计。 */
    fun create(
        accountStore: AccountStore? = null,
        onRequestSync: () -> Unit = { accountStore?.requestSync() },
    ): ProfileStore {
        val space = accountStore?.state?.value.noteSpace()
        return ProfileStore(
            parent = CoroutineScope(Dispatchers.Main.immediate),
            statsRepository = { notesRepository(space) },
            session = accountStore?.session,
            exitCoordinator = accountStore?.exits,
            onClearLocalAccountData = ::clearAccountNotes,
            discardCachedAvatar = ::deleteIosCachedAvatarFile,
            onRequestSync = onRequestSync,
        )
    }
}

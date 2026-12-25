package com.lazynotes.shared.profile

import android.content.Context
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.clearAccountNotes
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

private fun isRemoteUrl(path: String): Boolean =
    path.startsWith("https://", ignoreCase = true) || path.startsWith("http://", ignoreCase = true)

private fun sameDirectory(a: File?, b: File): Boolean {
    if (a == null) return false
    return runCatching { a.canonicalFile == b.canonicalFile }
        .getOrElse { a.absoluteFile == b.absoluteFile }
}

private fun deleteAvatarInTempDirectory(path: String, tempDir: File) {
    if (path.isBlank() || isRemoteUrl(path)) return
    val file = File(path)
    if (sameDirectory(file.parentFile, tempDir)) {
        file.delete()
    }
}

/** 仅删除位于应用私有临时头像缓存目录下的文件，安全忽略外部文件与网络 URL。 */
internal fun deleteCachedAvatarFile(context: Context, path: String) {
    val tempDir = File(context.applicationContext.cacheDir, "avatars")
    deleteAvatarInTempDirectory(path = path, tempDir = tempDir)
}

/**
 * Android 待上传头像临时文件读写与清理实现。
 * 远端头像的下载与磁盘缓存交由 Coil 负责。
 */
internal class AndroidAvatarFileStore internal constructor(
    private val tempDirProvider: () -> File,
) : AvatarFileStore {
    constructor(context: Context) : this(
        tempDirProvider = { File(context.applicationContext.cacheDir, "avatars") },
    )

    override fun readBytes(path: String, maxBytes: Int): ByteArray {
        val file = File(path)
        require(file.isFile) { "头像文件不存在" }
        val length = file.length()
        require(length in 1L..maxBytes.toLong()) { "头像文件大小超出限制" }
        return file.readBytes()
    }

    override fun discard(path: String) = deleteAvatarInTempDirectory(path, tempDirProvider())
}

/**
 * 个人主页及子页状态机入口：按需订阅当前空间统计与账号退出协调器，资料变更统一回写 [accountStore]。
 *
 * @param observeStats 是否订阅本地笔记与标签统计；个人信息、设置与账号安全页传 false 避免重复查询。
 * @param observeExitDialogs 是否订阅退出登录与注销弹层；仅资料编辑页传 false 避免离页触发退出协调器清理。
 */
fun createProfileStore(
    context: Context,
    parent: CoroutineScope,
    accountStore: AccountStore? = null,
    onRequestSync: () -> Unit = { accountStore?.requestSync() },
    observeStats: Boolean = true,
    observeExitDialogs: Boolean = true,
): ProfileStore {
    val app = context.applicationContext
    val space = accountStore?.state?.value.noteSpace()
    return ProfileStore(
        parent = CoroutineScope(parent.coroutineContext + Dispatchers.Main.immediate),
        statsRepository = { notesRepository(app, space) },
        session = accountStore?.session,
        service = accountStore?.profileService ?: SimulatedProfileService,
        exitCoordinator = accountStore?.exits.takeIf { observeExitDialogs },
        onClearLocalAccountData = { userId -> clearAccountNotes(app, userId) },
        discardCachedAvatar = { path -> deleteCachedAvatarFile(app, path) },
        onRequestSync = onRequestSync,
        subscribeStats = observeStats,
    )
}

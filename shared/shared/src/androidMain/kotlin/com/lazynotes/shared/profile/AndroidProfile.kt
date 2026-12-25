package com.lazynotes.shared.profile

import android.content.Context
import android.util.AtomicFile
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.notes.clearAccountNotes
import com.lazynotes.shared.notes.notesRepository
import com.lazynotes.shared.notes.noteSpace
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** 仅删除位于应用私有 `cache/avatars` 目录下的临时或缓存头像，避免误删外部文件。 */
internal fun deleteCachedAvatarFile(context: Context, path: String) {
    val file = File(path)
    if (file.parentFile == File(context.applicationContext.cacheDir, "avatars")) file.delete()
}

/** Android 头像本地文件读写与按 `avatarFileID` 索引的缓存实现。 */
internal class AndroidAvatarFileStore(context: Context) : AvatarFileStore {
    private val app = context.applicationContext
    private val avatarsDir: File get() = File(app.cacheDir, "avatars")

    override fun readBytes(path: String, maxBytes: Int): ByteArray {
        val file = File(path)
        require(file.isFile) { "头像文件不存在" }
        val length = file.length()
        require(length in 1L..maxBytes.toLong()) { "头像文件大小超出限制" }
        return file.readBytes()
    }

    override fun findCached(userId: String, fileId: String): String? {
        val file = File(avatarsDir, cachedAvatarFileName(userId, fileId))
        return file.absolutePath.takeIf { file.isFile && file.length() > 0L }
    }

    override fun saveCached(userId: String, fileId: String, bytes: ByteArray): String {
        avatarsDir.mkdirs()
        val file = File(avatarsDir, cachedAvatarFileName(userId, fileId))
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(bytes)
            atomic.finishWrite(output)
        } catch (error: Exception) {
            atomic.failWrite(output)
            throw error
        }
        return file.absolutePath
    }

    override fun discard(path: String) = deleteCachedAvatarFile(app, path)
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

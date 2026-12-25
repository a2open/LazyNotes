package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AuthRejectedException
import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.cloudbase.CloudBaseHttpException
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal const val MAX_AVATAR_UPLOAD_BYTES = 1024 * 1024

/**
 * 基于 CloudBase `userProfile` 云函数的真实个人资料服务：
 * - 昵称落库 `profiles/{uid}`，按扩展字素簇校验长度并规范化；
 * - 头像经云函数写入私有存储 `avatars/{uid}/` 并回写 `profiles/{uid}.avatarFileID`，成功后由服务端清理旧文件；
 * - 读取时命中本地按 `avatarFileID` 索引的缓存则跳过下载，未命中再通过短期签名 URL 拉取并缓存。
 */
@OptIn(ExperimentalEncodingApi::class)
internal class CloudBaseProfileService(
    private val client: CloudBaseClient,
    private val tokenFor: (String) -> String?,
    private val files: AvatarFileStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onRejected: (userId: String, usedToken: String) -> Unit = { _, _ -> },
    private val onAccessTokenExpired: (userId: String, usedToken: String) -> Unit = { _, _ -> },
) : ProfileService {

    override suspend fun fetchProfile(userId: String): RemoteProfile {
        val (usedToken, response) = callProfile<GetProfileRequest, GetProfileResponse>(userId, GetProfileRequest())
        verifyActive(userId, usedToken, response.access, response.uid)
        val nickname = ProfileInputRules.normalizeNickname(response.nickname)
        val fileId = response.avatarFileID?.trim()?.ifEmpty { null }
        val avatar = resolveAvatar(userId, fileId, response.avatarUrl)
        return RemoteProfile(nickname = nickname, avatar = avatar)
    }

    override suspend fun saveNickname(userId: String, nickname: String?): String? {
        val normalized = ProfileInputRules.normalizeNickname(nickname)
        require(normalized == null || ProfileInputRules.isNicknameValid(normalized)) { "昵称超过长度上限" }
        val (usedToken, response) = callProfile<UpdateNicknameRequest, UpdateNicknameResponse>(
            userId,
            UpdateNicknameRequest(nickname = normalized),
        )
        verifyActive(userId, usedToken, response.access, response.uid)
        return ProfileInputRules.normalizeNickname(response.nickname)
    }

    override suspend fun replaceAvatar(userId: String, sourcePath: String, previousAvatarUrl: String?): String {
        val cleaned = sourcePath.trim()
        require(cleaned.isNotEmpty()) { "头像来源不能为空" }
        val bytes = withContext(ioDispatcher) { files.readBytes(cleaned, MAX_AVATAR_UPLOAD_BYTES) }
        require(isSupportedImageBytes(bytes)) { "仅支持 JPEG 或 PNG 头像" }
        val (usedToken, response) = callProfile<ReplaceAvatarRequest, ReplaceAvatarResponse>(
            userId,
            ReplaceAvatarRequest(imageBase64 = Base64.encode(bytes)),
        )
        verifyActive(userId, usedToken, response.access, response.uid)
        val fileId = response.avatarFileID?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("Missing avatarFileID")
        val cachedPath = withContext(ioDispatcher) { files.saveCached(userId, fileId, bytes) }
        // 上传成功后清理选择器生成的临时缩略图，保留稳定的远程缓存文件。
        if (cleaned != cachedPath) {
            withContext(ioDispatcher) { trySuspend { files.discard(cleaned) } }
        }
        return cachedPath
    }

    private suspend fun resolveAvatar(userId: String, fileId: String?, signedUrl: String?): RemoteAvatar {
        if (fileId == null) return RemoteAvatar.None
        val cached = withContext(ioDispatcher) { files.findCached(userId, fileId) }
        if (cached != null) return RemoteAvatar.Ready(cached)
        val url = signedUrl?.trim()?.takeIf { it.startsWith("https://") } ?: return RemoteAvatar.Unavailable
        return trySuspend {
            val bytes = client.downloadBytes(url, MAX_AVATAR_UPLOAD_BYTES * 2)
            // 仅缓存有效图片字节，防止网关异常页污染本地缓存后永久命中。
            check(isSupportedImageBytes(bytes)) { "Downloaded avatar is not a supported image" }
            val path = withContext(ioDispatcher) { files.saveCached(userId, fileId, bytes) }
            RemoteAvatar.Ready(path)
        }.getOrElse { RemoteAvatar.Unavailable }
    }

    private suspend inline fun <reified Req, reified Res> callProfile(
        userId: String,
        body: Req,
    ): Pair<String, Res> {
        val token = tokenFor(userId) ?: throw IllegalStateException("No active access token")
        val response = try {
            client.callFunction<Req, Res>("userProfile", body, token)
        } catch (error: CloudBaseHttpException) {
            if (error.statusCode == 401) onAccessTokenExpired(userId, token)
            throw error
        }
        return token to response
    }

    private fun verifyActive(expectedUid: String, usedToken: String, access: String?, uid: String?) {
        if (access == "REAUTHENTICATE") {
            onRejected(expectedUid, usedToken)
            throw AuthRejectedException("Profile access rejected")
        }
        check(access == "ACTIVE" && uid == expectedUid) { "Unexpected profile response: $access" }
    }

    @Serializable
    private data class GetProfileRequest(val action: String = "get")

    @Serializable
    private data class GetProfileResponse(
        val access: String? = null,
        val uid: String? = null,
        val nickname: String? = null,
        val avatarFileID: String? = null,
        val avatarUrl: String? = null,
    )

    @Serializable
    private data class UpdateNicknameRequest(
        val action: String = "updateNickname",
        val nickname: String? = null,
    )

    @Serializable
    private data class UpdateNicknameResponse(
        val access: String? = null,
        val uid: String? = null,
        val nickname: String? = null,
    )

    @Serializable
    private data class ReplaceAvatarRequest(
        val action: String = "replaceAvatar",
        val imageBase64: String,
    )

    @Serializable
    private data class ReplaceAvatarResponse(
        val access: String? = null,
        val uid: String? = null,
        val avatarFileID: String? = null,
    )
}

private fun isSupportedImageBytes(bytes: ByteArray): Boolean {
    if (bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte()) {
        return true
    }
    return bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4e.toByte() &&
        bytes[3] == 0x47.toByte() && bytes[4] == 0x0d.toByte() && bytes[5] == 0x0a.toByte() &&
        bytes[6] == 0x1a.toByte() && bytes[7] == 0x0a.toByte()
}

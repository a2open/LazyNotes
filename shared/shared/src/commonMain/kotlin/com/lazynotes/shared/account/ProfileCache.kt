package com.lazynotes.shared.account

import com.lazynotes.shared.profile.ProfileInputRules
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val MAX_PROFILE_SNAPSHOT_BYTES = 64 * 1024

/**
 * 已登录账号的本地展示资料快照，供冷启动在联网前立即回填昵称、邮箱与头像来源。
 * @property userId 对应账号的稳定标识，读取时必须与当前恢复的会话 UID 一致。
 * @property email 最近一次确认的账号邮箱。
 * @property nickname 最近一次确认的自定义昵称，未设置或清空时为 null。
 * @property avatarUrl 最近一次确认的远端头像 HTTPS 链接，供图片库按稳定 URL 路径离线命中磁盘缓存。
 */
internal data class CachedProfile(
    val userId: String,
    val email: String? = null,
    val nickname: String? = null,
    val avatarUrl: String? = null,
)

/**
 * 本地个人资料快照原始文本存储契约，各平台按环境独立原子落盘，与安全凭据（[SessionVault]）隔离。
 * 所有方法仅在后台 IO 线程串行调用；遇到编码损坏或超限时由平台实现自行清理并返回 null，不得阻断冷启动。
 */
internal interface ProfileSnapshotStorage {
    /** 读取当前环境的原始快照文本；无快照或编码损坏时返回 null。 */
    fun read(): String?

    /** 原子写入原始快照文本。 */
    fun write(value: String)

    /** 清理当前环境的快照文件，允许重复调用。 */
    fun clear()
}

/** 未配置环境或测试未注入本地快照存储时的安全空实现。 */
internal object NoOpProfileSnapshotStorage : ProfileSnapshotStorage {
    override fun read(): String? = null
    override fun write(value: String) = Unit
    override fun clear() = Unit
}

/**
 * 本地个人资料快照协调器：统一管理编解码、UID 校验、损坏自清与并发串行化。
 * 头像图片文件本身由双端图片库（Coil / Nuke）按稳定 URL 路径磁盘缓存，快照仅保存元数据。
 */
internal class ProfileCache(
    private val storage: ProfileSnapshotStorage = NoOpProfileSnapshotStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()
    private var lastPersisted: CachedProfile? = null
    private val isEnabled: Boolean get() = storage !== NoOpProfileSnapshotStorage

    /** 仅将已通过服务端核验的活跃会话资料同步到本地快照，供下次冷启动离线即时展示。 */
    fun observe(scope: CoroutineScope, state: StateFlow<AccountState?>) {
        if (!isEnabled) return
        state
            .map { current ->
                current?.takeIf { it.access == AccountAccess.Active }
                    ?.let { it.scope to it.toCachedProfile() }
            }
            .distinctUntilChanged()
            .onEach { entry ->
                if (entry != null) persist(entry.first, state)
            }
            .launchIn(scope)
    }

    /** 读取并校验指定 [userId] 的本地资料快照；无缓存、UID 不匹配或损坏时返回 null。 */
    suspend fun read(userId: String): CachedProfile? {
        if (!isEnabled) return null
        return lock.withLock {
            val raw = withContext(ioDispatcher) {
                trySuspend { storage.read() }.getOrNull()
            } ?: run {
                lastPersisted = null
                return@withLock null
            }
            when (val decoded = decodeProfileCache(raw, userId)) {
                is DecodeProfileResult.Valid -> {
                    lastPersisted = decoded.profile
                    decoded.profile
                }

                DecodeProfileResult.Mismatch -> {
                    lastPersisted = null
                    null
                }

                DecodeProfileResult.Corrupted -> {
                    lastPersisted = null
                    withContext(ioDispatcher) { trySuspend { storage.clear() } }
                    null
                }
            }
        }
    }

    /** 清理当前环境的资料快照，允许重复调用。 */
    suspend fun clear() {
        if (!isEnabled) return
        lock.withLock {
            lastPersisted = null
            withContext(ioDispatcher) {
                trySuspend { storage.clear() }
            }
        }
    }

    private suspend fun persist(owner: SessionScope, state: StateFlow<AccountState?>) {
        lock.withLock {
            val current = state.value
            if (current?.scope !== owner || current.access != AccountAccess.Active) return
            val latest = current.toCachedProfile()
            if (latest == lastPersisted) return
            val written = withContext(ioDispatcher) {
                trySuspend { storage.write(encodeProfileCache(latest)) }.isSuccess
            }
            if (written) lastPersisted = latest
        }
    }

    private fun AccountState.toCachedProfile(): CachedProfile = CachedProfile(
        userId = userId,
        email = email,
        nickname = nickname,
        avatarUrl = sanitizeRemoteAvatarUrl(avatarUrl),
    )
}

/** 仅持久化远端 HTTPS 头像链接，不落盘临时本地文件路径。 */
@Serializable
internal data class StoredProfileSnapshot(
    @SerialName("uid") val userId: String,
    val email: String? = null,
    val nickname: String? = null,
    @SerialName("avatarUrl") val avatarUrl: String? = null,
)

private val profileCacheJson = Json { ignoreUnknownKeys = true }

private fun sanitizeRemoteAvatarUrl(url: String?): String? =
    url?.trim()?.takeIf { it.startsWith("https://") }

internal fun encodeProfileCache(profile: CachedProfile): String {
    val snapshot = StoredProfileSnapshot(
        userId = profile.userId,
        email = profile.email?.trim()?.ifEmpty { null },
        nickname = ProfileInputRules.normalizeNickname(profile.nickname),
        avatarUrl = sanitizeRemoteAvatarUrl(profile.avatarUrl),
    )
    return profileCacheJson.encodeToString(snapshot)
}

/**
 * 解析本地资料快照 JSON。
 * 返回 [DecodeProfileResult.Corrupted] 表示文件结构损坏，调用方应清理缓存文件；
 * 返回 [DecodeProfileResult.Mismatch] 表示缓存归属其他账号，避免跨账号串用。
 */
internal sealed interface DecodeProfileResult {
    data class Valid(val profile: CachedProfile) : DecodeProfileResult
    data object Mismatch : DecodeProfileResult
    data object Corrupted : DecodeProfileResult
}

internal fun decodeStoredSnapshot(raw: String): StoredProfileSnapshot? =
    runCatching {
        profileCacheJson.decodeFromString<StoredProfileSnapshot>(raw).also {
            check(it.userId.isNotBlank())
        }
    }.getOrNull()

internal fun decodeProfileCache(
    raw: String,
    expectedUserId: String,
): DecodeProfileResult {
    val parsed = decodeStoredSnapshot(raw) ?: return DecodeProfileResult.Corrupted
    if (parsed.userId != expectedUserId) return DecodeProfileResult.Mismatch
    return DecodeProfileResult.Valid(
        CachedProfile(
            userId = parsed.userId,
            email = parsed.email?.trim()?.ifEmpty { null },
            nickname = ProfileInputRules.normalizeNickname(parsed.nickname),
            avatarUrl = sanitizeRemoteAvatarUrl(parsed.avatarUrl),
        ),
    )
}

package com.lazynotes.shared.sync

import com.lazynotes.shared.account.AuthRejectedException
import com.lazynotes.shared.account.AuthTokens
import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.cloudbase.CloudBaseHttpException
import kotlinx.serialization.Serializable

/** 同序号时继续按对象类型和 ID 排序，避免分页边界漏项。 */
@Serializable
internal data class PullKey(val serverSeq: Long, val entityType: String, val entityId: String) :
    Comparable<PullKey> {
    override fun compareTo(other: PullKey): Int =
        compareValuesBy(this, other, PullKey::serverSeq, PullKey::entityType, PullKey::entityId)
}

@Serializable
internal data class RemoteChange(
    val serverSeq: Long,
    val entityType: String,
    val entityId: String,
    val deleted: Boolean,
    val body: String? = null,
    val createdAtMs: Long? = null,
    val updatedAtMs: Long? = null,
    val tagIds: List<String>? = null,
    val name: String? = null,
) {
    val key get() = PullKey(serverSeq, entityType, entityId)
}

/** 补充标签只用于还原关联，游标取主列表末项。 */
internal data class PullPage(
    val changes: List<RemoteChange>,
    val tags: List<RemoteChange> = emptyList(),
    val hasMore: Boolean = false,
    val reset: Boolean = false,
)

@Serializable
private class PullRequest(val cursor: PullKey?, val limit: Int)

@Serializable
private class PullResponse(
    val access: String,
    val uid: String? = null,
    val changes: List<RemoteChange>? = null,
    val tags: List<RemoteChange>? = null,
    val hasMore: Boolean? = null,
)

/** 身份或协议异常时整页丢弃，保留原游标重试。 */
internal suspend fun CloudBaseClient.pull(
    tokens: AuthTokens,
    cursor: PullKey?,
    limit: Int = 20
): PullPage {
    val result = try {
        callFunction<PullRequest, PullResponse>(
            "syncPull",
            PullRequest(cursor, limit),
            tokens.accessToken
        )
    } catch (error: CloudBaseHttpException) {
        if (error.statusCode == 401) throw AccessTokenRejectedException()
        throw error
    }
    if (result.access == "REAUTHENTICATE") throw AuthRejectedException()
    check(result.uid == tokens.userId)
    if (result.access == "RESET") {
        check(cursor != null)
        return PullPage(emptyList(), reset = true)
    }
    check(result.access == "ACTIVE")
    val changes = checkNotNull(result.changes)
    check(changes.size <= limit)
    return PullPage(changes, checkNotNull(result.tags), checkNotNull(result.hasMore))
}

/** 老游标缺失复合键时从头读取，已应用的删除记录仍然生效。 */
internal fun SyncCursorEntity.pullKey(): PullKey? {
    if (lastServerSeq <= 0 || lastEntityType == null || lastEntityId.isNullOrBlank()) return null
    if (lastEntityType != SyncEntityType.NOTE && lastEntityType != SyncEntityType.TAG) return null
    return PullKey(lastServerSeq, lastEntityType, lastEntityId)
}

/** 严格检查分页进度和补充标签范围，异常响应不得推进游标。 */
internal fun PullPage.validateAfter(cursor: PullKey?) {
    require(!hasMore || changes.isNotEmpty())
    var previous = cursor
    val references = mutableSetOf<String>()
    val seen = mutableSetOf<Pair<String, String>>()
    for (row in changes + tags) {
        require(row.entityType == SyncEntityType.NOTE || row.entityType == SyncEntityType.TAG)
        require(row.serverSeq > 0 && row.entityId.isNotBlank() && seen.add(row.entityType to row.entityId))
    }
    for (row in changes) {
        require(previous == null || row.key > previous)
        previous = row.key
        if (!row.deleted && row.entityType == SyncEntityType.NOTE) references.addAll(row.tagIds.orEmpty())
    }
    require(tags.all { it.entityType == SyncEntityType.TAG && it.entityId in references })
}

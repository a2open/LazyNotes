package com.lazynotes.shared.sync

import com.lazynotes.shared.account.AuthRejectedException
import com.lazynotes.shared.account.AuthTokens
import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.cloudbase.CloudBaseHttpException
import com.lazynotes.shared.notes.NoteSpace
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** 只发送冻结载荷与稳定标识，账号由云函数运行时确定。 */
@Serializable
private class PushRequest(
    val opId: String,
    val entityId: String,
    val entityType: String,
    val action: String,
    val payload: JsonElement?,
)

@Serializable
private class PushResponse(
    val access: String,
    val uid: String? = null,
    val opId: String? = null,
    val serverSeq: Long? = null,
    val deleted: Boolean? = null,
    val reason: String? = null,
)

/** 只有归属明确且协议已知的拒绝才可终止该版本的重试。 */
internal enum class PushRejection { CONTENT_REJECTED, OP_ID_CONFLICT }

internal class PushRejectedException(val reason: PushRejection) : Exception()

internal data class PushReceipt(val serverSeq: Long, val deleted: Boolean)

/** 网关拒绝本次访问令牌，刷新凭据仍可能有效。 */
internal class AccessTokenRejectedException : Exception()

/** 回执缺字段或归属不符时保留原操作，绝不按对象批量确认。 */
internal suspend fun CloudBaseClient.push(
    tokens: AuthTokens,
    op: SyncOperationEntity
): PushReceipt {
    require(op.spaceId == NoteSpace.Account(tokens.userId).spaceId)
    val request = PushRequest(
        op.opId,
        op.entityId,
        op.entityType,
        op.action,
        op.payloadJson?.let(Json::parseToJsonElement),
    )
    val result = try {
        callFunction<PushRequest, PushResponse>("syncPush", request, tokens.accessToken)
    } catch (error: CloudBaseHttpException) {
        if (error.statusCode == 401) throw AccessTokenRejectedException()
        throw error
    }
    // 只有云函数核验账号后明确要求重登，才终止当前会话。
    if (result.access == "REAUTHENTICATE") throw AuthRejectedException()
    check(result.uid == tokens.userId && result.opId == op.opId)
    if (result.access == "INVALID" && result.serverSeq == null && result.deleted == null) {
        val reason = PushRejection.entries.firstOrNull { it.name == result.reason }
        if (reason != null && (reason == PushRejection.OP_ID_CONFLICT || op.action == SyncAction.UPSERT)) {
            throw PushRejectedException(reason)
        }
    }
    check(result.access == "ACTIVE" && result.reason == null)
    val seq = checkNotNull(result.serverSeq)
    val deleted = checkNotNull(result.deleted)
    check(seq > 0 && (op.action != SyncAction.DELETE || deleted))
    return PushReceipt(seq, deleted)
}

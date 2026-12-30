package com.lazynotes.shared.sync

import com.lazynotes.shared.account.CloudBaseAuth
import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.notes.NoteSpace
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/** 仅用于独立临时账号。写入真实操作与删除标记，联调后须按临时 UID 清理。 */
class CloudBasePushLiveTest {
    @Test
    fun concurrentWritesAndLostReceipts() {
        assumeTrue(System.getenv("LAZYNOTES_TEST_PUSH") == "1")
        val client = CloudBaseClient(requireNotNull(System.getenv("LAZYNOTES_TEST_ENV")))
        try {
            runBlocking {
                val auth = CloudBaseAuth(client)
                val tokens = auth.login(
                    requireNotNull(System.getenv("LAZYNOTES_TEST_EMAIL")),
                    requireNotNull(System.getenv("LAZYNOTES_TEST_PASSWORD")),
                )
                auth.verifyAccess(tokens)
                val id = UUID.randomUUID().toString()
                val edits = (1L..6L).map { rev ->
                    SyncOperationEntity(
                        opId = "$id-$rev",
                        spaceId = NoteSpace.Account(tokens.userId).spaceId,
                        entityType = SyncEntityType.NOTE,
                        entityId = id,
                        action = SyncAction.UPSERT,
                        localRev = rev,
                        payloadJson = SyncPayloadCodec.encodeNote("样例$rev", 1, rev, emptyList()),
                        createdAtMs = rev,
                    )
                }
                // 同一账号验证内容拒绝不占用序号，重复操作不能用不同正文冒领成功回执。
                val base = edits.first().copy(opId = "$id-limit", entityId = "$id-boundary")
                fun note(body: String, tags: List<String> = emptyList()) = base.copy(
                    payloadJson = SyncPayloadCodec.encodeNote(body, 1, 1, tags),
                )

                val tagIds = List(9) { "$id-tag-$it" }
                tagIds.forEachIndexed { index, tagId ->
                    val name = "标签$index"
                    client.push(
                        tokens,
                        base.copy(
                            opId = tagId, entityType = "TAG", entityId = tagId,
                            payloadJson = SyncPayloadCodec.encodeTag(name, name),
                        )
                    )
                }
                val limit = "字".repeat(999) + "a\u1ACF"
                val accepted = client.push(tokens, note(limit, tagIds))
                val conflict =
                    assertFailsWith<PushRejectedException> { client.push(tokens, note("不同正文")) }
                assertEquals(PushRejection.OP_ID_CONFLICT, conflict.reason)
                val invalid = listOf(
                    note(limit + "字"), note(" \uFEFF"), note("正文", tagIds + "$id-extra"),
                    note("正文", listOf(tagIds.first(), tagIds.first())),
                    base.copy(
                        entityType = "TAG",
                        payloadJson = SyncPayloadCodec.encodeTag("wo\uFEFFrk", "WORK")
                    ),
                )
                invalid.forEachIndexed { index, op ->
                    val failure = assertFailsWith<PushRejectedException> {
                        client.push(tokens, op.copy(opId = "$id-invalid-$index"))
                    }
                    assertEquals(PushRejection.CONTENT_REJECTED, failure.reason)
                }
                assertEquals(accepted, client.push(tokens, note(limit, tagIds)))
                // 真实 PG Document 并发下，普通读后写可能令不同操作共用同一序号。
                val receipts =
                    (edits + edits.first()).map { op -> async { client.push(tokens, op) } }
                        .awaitAll()
                assertEquals(accepted.serverSeq + 1, receipts.minOf { it.serverSeq })
                assertEquals(edits.size, receipts.map { it.serverSeq }.distinct().size)
                assertEquals(receipts.first(), receipts.last())
                val deleted = client.push(
                    tokens,
                    edits.first().copy(
                        opId = "$id-delete",
                        action = SyncAction.DELETE,
                        localRev = Long.MAX_VALUE,
                        payloadJson = null,
                    )
                )
                assertTrue(deleted.deleted && deleted.serverSeq > receipts.maxOf { it.serverSeq })
                assertEquals(receipts.first(), client.push(tokens, edits.first()))
                assertEquals(deleted, client.push(tokens, edits.first().copy(opId = "$id-late")))
            }
        } finally {
            client.close()
        }
    }
}

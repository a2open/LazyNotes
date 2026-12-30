package com.lazynotes.shared.sync

import com.lazynotes.shared.account.CloudBaseAuth
import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.notes.NoteSpace
import java.util.UUID
import kotlin.test.*
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/** 仅对可清理的独立临时账号运行。强制每页一条，验证跨集合游标、补充关联和删除。 */
class CloudBasePullLiveTest {
    @Test
    fun crossCollectionPagination() {
        assumeTrue(System.getenv("LAZYNOTES_TEST_PULL") == "1")
        val client = CloudBaseClient(requireNotNull(System.getenv("LAZYNOTES_TEST_ENV")))
        try {
            runBlocking {
                val api = CloudBaseAuth(client)
                val tokens = api.login(
                    requireNotNull(System.getenv("LAZYNOTES_TEST_EMAIL")),
                    requireNotNull(System.getenv("LAZYNOTES_TEST_PASSWORD")),
                )
                api.verifyAccess(tokens)
                val id = UUID.randomUUID().toString()
                suspend fun write(type: String, rev: Long, payload: String?) = client.push(
                    tokens,
                    SyncOperationEntity(
                        "$id-$rev",
                        NoteSpace.Account(tokens.userId).spaceId,
                        type,
                        "$type-$id",
                        if (payload == null) "DELETE" else "UPSERT",
                        rev,
                        payload,
                        createdAtMs = rev,
                    ),
                )

                val tag = write("TAG", 1, SyncPayloadCodec.encodeTag("初始", "初始"))
                val note =
                    write("NOTE", 2, SyncPayloadCodec.encodeNote("样例", 1, 2, listOf("TAG-$id")))
                val rename = write("TAG", 3, SyncPayloadCodec.encodeTag("改名", "改名"))
                // 后写的 ID 排在前面，避免把按 ID 截断误判为按序号分页。
                for (index in 1..3) {
                    client.push(
                        tokens,
                        SyncOperationEntity(
                            "$id-extra-$index",
                            NoteSpace.Account(tokens.userId).spaceId,
                            "NOTE",
                            "0-$id-$index",
                            "UPSERT",
                            1,
                            SyncPayloadCodec.encodeNote("分页样例", 1, 1, emptyList()),
                            createdAtMs = 1,
                        )
                    )
                }
                val first = client.pull(tokens, PullKey(tag.serverSeq, "TAG", "TAG-$id"), 1)
                assertTrue(first.hasMore)
                assertEquals(note.serverSeq, first.changes.single().serverSeq)
                assertEquals("改名", first.tags.single().name)
                val next = client.pull(tokens, first.changes.single().key, 1)
                assertEquals(rename.serverSeq, next.changes.single().serverSeq)
                assertTrue(next.hasMore)
                val rest = client.pull(tokens, next.changes.single().key)
                assertEquals(3, rest.changes.size)
                assertFalse(rest.hasMore)
                write("TAG", 4, null)
                write("NOTE", 5, null)
                val end = client.pull(tokens, rest.changes.last().key)
                assertEquals(listOf("TAG", "NOTE"), end.changes.map { it.entityType })
                assertTrue(end.changes.all { it.deleted && it.body == null && it.name == null })
                assertTrue(client.pull(tokens, end.changes.last().key).changes.isEmpty())
                assertTrue(client.pull(tokens, PullKey(1000000000, "NOTE", id)).reset)
                suspend fun scan(size: Int): List<PullKey> {
                    val keys = mutableListOf<PullKey>()
                    do {
                        val page = client.pull(tokens, keys.lastOrNull(), size)
                        page.validateAfter(keys.lastOrNull())
                        keys.addAll(page.changes.map { it.key })
                    } while (page.hasMore)
                    return keys
                }

                val all = scan(20)
                assertTrue(all.containsAll(end.changes.map { it.key }))
                assertEquals(all, scan(2))
            }
        } finally {
            client.close()
        }
    }
}

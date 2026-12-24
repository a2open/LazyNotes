package com.lazynotes.shared.notes

import com.lazynotes.shared.account.AuthRejectedException
import com.lazynotes.shared.account.AuthTokens
import com.lazynotes.shared.cloudbase.CloudBaseClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.HttpHeaders
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.awaitCancellation

class CloudBasePushTest {
    /** 虚拟时间推进至超时，模拟服务端提交后响应丢失。 */
    @Test
    fun lostReceiptTimesOut() = runTest {
        var committed = false
        val result = attemptPush {
            committed = true
            awaitCancellation()
        }
        assertTrue(committed)
        assertNull(result)
    }

    /** 错误账号、操作或序号均不能确认本地队列。 */
    @Test
    fun receiptMustMatch() = runTest {
        val replies = listOf(
            """{"access":"ACTIVE","uid":"b","opId":"op","serverSeq":1,"deleted":false}""",
            """{"access":"ACTIVE","uid":"a","opId":"other","serverSeq":1,"deleted":false}""",
            """{"access":"ACTIVE","uid":"a","opId":"op","serverSeq":0,"deleted":false}""",
            """{"access":"REAUTHENTICATE"}""",
            """{"access":"ACTIVE","uid":"a","opId":"op","serverSeq":7,"deleted":false}""",
        ).iterator()
        val client = CloudBaseClient("test-env") {
            HttpClient(MockEngine { request ->
                assertEquals("/v1/functions/syncPush", request.url.encodedPath)
                assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
                val body = request.body.toByteArray().decodeToString()
                assertFalse(body.contains("account:a"))
                assertTrue(body.contains(""""payload":{"body":"正文""""))
                respond(replies.next())
            })
        }
        try {
            val tokens = AuthTokens("a", "token", "refresh", 300)
            val op = SyncOperationEntity(
                "op", "account:a", "NOTE", "n", "UPSERT", 1,
                SyncPayloadCodec.encodeNote("正文", 1, 1, emptyList()), createdAtMs = 1,
            )
            repeat(3) { assertFailsWith<IllegalStateException> { client.push(tokens, op) } }
            assertFailsWith<AuthRejectedException> { client.push(tokens, op) }
            assertEquals(PushReceipt(7, false), client.push(tokens, op))
        } finally {
            client.close()
        }
    }
}

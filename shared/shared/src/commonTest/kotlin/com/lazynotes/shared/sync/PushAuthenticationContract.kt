package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountOperation
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.CloudBaseAuth
import com.lazynotes.shared.account.MemoryVault
import com.lazynotes.shared.cloudbase.CloudBaseClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlin.test.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** 401 触发续期或遇到在途续期时均只刷新一次。新令牌可确认原操作，账号明确拒绝才清理凭据。 */
internal suspend fun NoteRepositoryContract.pushAuthentication() = openDatabase { db ->
    for (refreshFirst in listOf(false, true)) {
        val space = NoteSpace.Account(if (refreshFirst) "a" else "b")
        val notes = RoomNoteRepository(db, space)
        notes.insert(Note("n", "待重试", 1))
        val repo = RoomSyncRepository(db, space)
        val opId = repo.listOperations().single().opId
        val gateway = PushGateway(space.userId, opId, rejectAccount = !refreshFirst)
        val vault = MemoryVault()
        // 使用串行调度器模拟账号主线程，等队首失败落库后再放行续期响应。
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            val store = AccountStore(
                this,
                CloudBaseAuth(gateway.client),
                vault,
                onClose = gateway.client::close
            )
            try {
                withTimeout(10_000) {
                    store.bindSync(gateway.client) { repo }
                    assertNull(store.signInInteractive("a@example.test", "test"))
                    gateway.uploading.await()
                    if (refreshFirst) {
                        store.refresh()
                        gateway.refreshing.await()
                    }
                    gateway.release401.complete(Unit)
                    gateway.refreshing.await()
                    repo.observeFailedCount().first { it == 1 }
                    assertEquals(AccountAccess.Active, store.state.value?.access)
                    assertNotNull(vault.read())
                    gateway.releaseRefresh.complete(Unit)
                    store.operation.first { it == AccountOperation.Idle }
                    store.requestSync()
                    if (gateway.rejectAccount) {
                        store.operation.first { it == AccountOperation.Rejected }
                        assertEquals(
                            AccountAccess.ReauthenticationRequired,
                            store.state.value?.access
                        )
                        assertNull(vault.read())
                        assertEquals(opId, repo.listOperations().single().opId)
                    } else {
                        repo.observeHead().first { it == null }
                        assertEquals(AccountAccess.Active, store.state.value?.access)
                        assertNotNull(vault.read())
                    }
                }
            } finally {
                store.close()
            }
        }
    }
}

/** 分别控制上传和续期的响应顺序，避免依赖网络速度或固定延时。 */
private class PushGateway(val uid: String, val opId: String, val rejectAccount: Boolean) {
    val uploading = CompletableDeferred<Unit>()
    val release401 = CompletableDeferred<Unit>()
    val refreshing = CompletableDeferred<Unit>()
    val releaseRefresh = CompletableDeferred<Unit>()
    val client = CloudBaseClient("test-env") {
        HttpClient(
            MockEngine { request ->
                when (request.url.encodedPath.substringAfterLast('/')) {
                    "signin" -> respond(tokenResponse("old"))
                    "token" -> {
                        assertTrue(refreshing.complete(Unit))
                        releaseRefresh.await()
                        respond(tokenResponse("new"))
                    }

                    "checkAccountAccess" -> respond("""{"access":"ACTIVE","uid":"$uid"}""")
                    "syncPush" -> {
                        assertTrue(request.body.toByteArray().decodeToString().contains(opId))
                        if (request.headers[HttpHeaders.Authorization] == "Bearer old") {
                            uploading.complete(Unit)
                            release401.await()
                            respond("", HttpStatusCode.Unauthorized)
                        } else {
                            assertEquals("Bearer new", request.headers[HttpHeaders.Authorization])
                            if (rejectAccount) respond("""{"access":"REAUTHENTICATE"}""")
                            else respond("""{"access":"ACTIVE","uid":"$uid","opId":"$opId","serverSeq":1,"deleted":false}""")
                        }
                    }

                    else -> error("未预期的请求")
                }
            }
        )
    }

    private fun tokenResponse(access: String) =
        """{"sub":"$uid","access_token":"$access","refresh_token":"refresh","expires_in":300}"""
}

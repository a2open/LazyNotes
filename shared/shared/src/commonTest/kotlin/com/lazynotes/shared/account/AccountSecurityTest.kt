package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.profile.DeleteRemoteOutcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class AccountSecurityTest {
    @Test
    fun changePasswordRequiresEmailAndMatchingFieldsAndRejectsDuplicateRequests() = runTest {
        val owner = SessionScope("alice")
        val calls = mutableListOf<String>()
        val client = CloudBaseClient("test") {
            HttpClient(
                MockEngine { request ->
                    assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
                    calls += request.method.value + " " + request.url.encodedPath
                    val body = request.body.toByteArray().decodeToString()
                    if (request.method == HttpMethod.Patch) {
                        assertContains(body, """"verify_code":"123456"""")
                        assertContains(body, """"old_password":"old"""")
                        assertContains(body, """"new_password":"NewPass1!"""")
                    } else assertContains(body, "email_code")
                    respond("{}")
                }
            )
        }
        val store = ChangePasswordStore(backgroundScope, AccountSecurity(client) { "token" }, owner)
        try {
            fun submit(confirm: String) = store.submit("old", "NewPass1!", confirm, " 123456 ")
            submit("NewPass1!")
            assertFalse(store.state.value.busy)
            store.sendCode()
            store.sendCode()
            store.state.first { !it.busy }
            assertTrue(store.state.value.sent)
            submit("different")
            assertEquals("两次输入的新密码不一致", store.state.value.message)
            submit("NewPass1!")
            submit("NewPass1!")
            store.state.first { !it.busy }
            assertTrue(store.state.value.completed)
            assertEquals(
                listOf(
                    "POST /auth/v1/user/reauthenticate",
                    "PATCH /auth/v1/user/password"
                ),
                calls
            )
        } finally {
            store.close()
            client.close()
        }
    }

    @Test
    fun failedPasswordRequestDoesNotReportCompletion() = runTest {
        val client = CloudBaseClient("test") {
            HttpClient(
                MockEngine { request ->
                    if (request.method == HttpMethod.Post) respond("{}")
                    else respond("""{"error":"invalid_password"}""", HttpStatusCode.BadRequest)
                }
            )
        }
        val store = ChangePasswordStore(
            backgroundScope,
            AccountSecurity(client) { "token" },
            SessionScope("a")
        )
        try {
            store.sendCode()
            store.state.first { !it.busy }
            store.submit("old", "NewPass1!", "NewPass1!", "123456")
            val failed = store.state.first { !it.busy }
            assertFalse(failed.completed)
            assertTrue(failed.sent)
            assertContains(failed.message, "检查当前密码")
        } finally {
            store.close()
            client.close()
        }
    }

    @Test
    fun deletionUsesOnlyServerConfirmationAndResumesWithOriginalSession() = runTest {
        val owner = SessionScope("alice")
        var active: SessionScope? = owner
        val replies = listOf(
            "CODE_SENT",
            "INVALID_CODE",
            "UNAVAILABLE",
            "CLEANUP_INTERRUPTED",
            "COMPLETED"
        ).iterator()
        val client = CloudBaseClient("test") {
            HttpClient(
                MockEngine { request ->
                    assertEquals("/v1/functions/deleteAccountData", request.url.encodedPath)
                    assertEquals("Bearer original", request.headers[HttpHeaders.Authorization])
                    assertFalse(request.body.toByteArray().decodeToString().contains("alice"))
                    respond("""{"status":"${replies.next()}"}""")
                }
            )
        }
        val service = AccountSecurity(client) { if (it === active) "original" else null }
        try {
            service.sendDeleteVerificationCode(owner, "alice@example.com")
            assertEquals(
                DeleteRemoteOutcome.InvalidCode,
                service.deleteAccount(owner, "123456", false)
            )
            assertEquals(
                DeleteRemoteOutcome.Unavailable,
                service.deleteAccount(owner, "123456", false)
            )
            assertEquals(
                DeleteRemoteOutcome.CleanupInterrupted,
                service.deleteAccount(owner, "123456", false)
            )
            active = null
            assertFails { service.sendPasswordCode(owner) }
            assertFails { service.deleteAccount(SessionScope("alice"), "", true) }
            assertEquals(DeleteRemoteOutcome.Completed, service.deleteAccount(owner, "", true))
            assertNull(owner.cleanupToken)
        } finally {
            client.close()
        }
    }
}

package com.lazynotes.shared.account

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlin.test.*
import kotlinx.coroutines.test.runTest

class CloudBaseAuthTest {
    @Test
    fun refreshDenialAndServiceFailureHaveDifferentRecoveryPaths() = runTest {
        val responses = listOf(
            HttpStatusCode.BadRequest to """{"error_code":4026}""",
            HttpStatusCode.ServiceUnavailable to """{"error_code":2}""",
            HttpStatusCode.OK to """{"access":"ACTIVE","uid":"other"}""",
            HttpStatusCode.OK to """{"access":"UNAVAILABLE"}""",
        ).iterator()
        val client = HttpClient(MockEngine {
            val (code, body) = responses.next()
            respond(body, code)
        })
        try {
            assertFailsWith<IllegalArgumentException> { CloudBaseAuth("example.com/path") }
            val api = CloudBaseAuth("test-env") { client }
            val tokens = Tokens("a", "access", "refresh", 120)
            assertFailsWith<AuthRejected> { api.refresh(tokens.refresh) }
            assertFailsWith<AuthUnavailable> { api.refresh(tokens.refresh) }
            assertFailsWith<AuthRejected> { api.verify(tokens) }
            assertFailsWith<AuthUnavailable> { api.verify(tokens) }
        } finally {
            client.close()
        }
    }
}

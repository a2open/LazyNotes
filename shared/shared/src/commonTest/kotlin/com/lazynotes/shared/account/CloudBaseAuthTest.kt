package com.lazynotes.shared.account

import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.cloudbase.isValidEnvironmentId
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
            HttpStatusCode.ServiceUnavailable to "<html>503 Service Unavailable</html>",
            HttpStatusCode.OK to """{"access":"ACTIVE","uid":"other"}""",
            HttpStatusCode.OK to """{"access":"UNAVAILABLE"}""",
        ).iterator()
        val httpClient = HttpClient(MockEngine {
            val (code, body) = responses.next()
            respond(body, code)
        })
        val cloudBase = CloudBaseClient("test-env") { httpClient }
        try {
            assertTrue(isValidEnvironmentId("lazynotes-dev"))
            assertFalse(isValidEnvironmentId("example.com/path"))
            val api = CloudBaseAuth(cloudBase)
            val tokens = AuthTokens("a", "access", "refresh", 120)
            assertFailsWith<AuthRejectedException> { api.refresh(tokens.refreshToken) }
            assertFailsWith<AuthUnavailableException> { api.refresh(tokens.refreshToken) }
            assertFailsWith<AuthRejectedException> { api.verifyAccess(tokens) }
            assertFailsWith<AuthUnavailableException> { api.verifyAccess(tokens) }
        } finally {
            cloudBase.close()
        }
    }

    @Test
    fun loginAndRefreshParseTypedResponsesAndSendExpectedPaths() = runTest {
        val paths = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        val responses = listOf(
            """{"sub":"u-1","access_token":"a-1","refresh_token":"r-1","expires_in":7200}""",
            """{"sub":"u-1","access_token":"a-2","refresh_token":"r-2","expires_in":3600}""",
            """{"access":"ACTIVE","uid":"u-1","email":"user@example.com"}""",
        ).iterator()
        val httpClient = HttpClient(MockEngine { request ->
            paths += request.url.encodedPath
            bodies += request.body.toByteArray().decodeToString()
            respond(responses.next(), HttpStatusCode.OK)
        })
        val cloudBase = CloudBaseClient("test-env") { httpClient }
        try {
            val api = CloudBaseAuth(cloudBase)
            val loggedIn = api.login(" user@example.com ", "secret")
            assertEquals("u-1", loggedIn.userId)
            assertEquals("a-1", loggedIn.accessToken)
            assertEquals("r-1", loggedIn.refreshToken)
            assertEquals(7200L, loggedIn.expiresInSeconds)

            val refreshed = api.refresh(loggedIn.refreshToken)
            assertEquals("r-2", refreshed.refreshToken)
            assertEquals(3600L, refreshed.expiresInSeconds)

            assertEquals("user@example.com", api.verifyAccess(refreshed))
            assertEquals(
                listOf("/auth/v1/signin", "/auth/v1/token", "/v1/functions/checkAccountAccess"),
                paths,
            )
            assertTrue(bodies[0].contains(""""username":"user@example.com""""))
            assertTrue(bodies[1].contains(""""grant_type":"refresh_token""""))
            assertEquals("{}", bodies[2])
        } finally {
            cloudBase.close()
        }
    }
}

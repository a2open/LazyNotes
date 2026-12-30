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
        val httpClient = HttpClient(
            MockEngine {
                val (code, body) = responses.next()
                respond(body, code)
            }
        )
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
        val httpClient = HttpClient(
            MockEngine { request ->
                paths += request.url.encodedPath
                bodies += request.body.toByteArray().decodeToString()
                respond(responses.next(), HttpStatusCode.OK)
            }
        )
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

    @Test
    fun signupFlowSendsExpectedPayloadsAndMapsErrors() = runTest {
        val paths = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        val responses = listOf(
            HttpStatusCode.OK to """{"verification_id":"vid-1","is_user":false,"expires_in":600}""",
            HttpStatusCode.OK to """{"verification_token":"vtok-1"}""",
            HttpStatusCode.OK to """{"sub":"u-new","access_token":"a-new","refresh_token":"r-new","expires_in":7200}""",
            HttpStatusCode.OK to """{"verification_id":"vid-2","is_user":true,"expires_in":600}""",
            HttpStatusCode.BadRequest to """{"error":"captcha_required","error_code":4028}""",
            HttpStatusCode.BadRequest to """{"error":"invalid_verification_code","error_code":4001}""",
            HttpStatusCode.BadRequest to """{"error":"weak_password","error_code":4005}""",
            HttpStatusCode.BadRequest to """{"error":"already_exists"}""",
        ).iterator()
        val httpClient = HttpClient(
            MockEngine { request ->
                paths += request.url.encodedPath
                bodies += request.body.toByteArray().decodeToString()
                val (code, body) = responses.next()
                respond(body, code)
            }
        )
        val cloudBase = CloudBaseClient("test-env") { httpClient }
        try {
            val api = CloudBaseAuth(cloudBase)
            val challenge = api.sendSignupCode(" new@example.com ")
            assertEquals("vid-1", challenge.verificationId)
            assertEquals(600L, challenge.expiresInSeconds)

            val token = api.verifyCode(challenge.verificationId, " 123456 ")
            assertEquals("vtok-1", token)

            val tokens = api.signUp(" new@example.com ", "Pass1234", token)
            assertEquals("u-new", tokens.userId)
            assertEquals(
                listOf("/auth/v1/verification", "/auth/v1/verification/verify", "/auth/v1/signup"),
                paths.take(3),
            )
            assertTrue(bodies[0].contains(""""target":"NOT_USER""""))
            assertTrue(bodies[1].contains(""""verification_code":"123456""""))
            // 遵循 Q27：注册不传 username。
            assertFalse(bodies[2].contains("username"))

            val registered =
                assertFailsWith<AuthActionException> { api.sendSignupCode("old@example.com") }
            assertEquals(AuthFailureReason.EmailAlreadyRegistered, registered.reason)

            val captcha =
                assertFailsWith<AuthActionException> { api.sendSignupCode("busy@example.com") }
            assertEquals(AuthFailureReason.RateLimited, captcha.reason)

            val badCode = assertFailsWith<AuthActionException> { api.verifyCode("vid-1", "000000") }
            assertEquals(AuthFailureReason.InvalidVerificationCode, badCode.reason)

            val weak = assertFailsWith<AuthActionException> {
                api.signUp(
                    "new@example.com",
                    "123",
                    "vtok-1"
                )
            }
            assertEquals(AuthFailureReason.WeakPassword, weak.reason)

            val exists = assertFailsWith<AuthActionException> {
                api.signUp(
                    "old@example.com",
                    "Pass1234",
                    "vtok-1"
                )
            }
            assertEquals(AuthFailureReason.EmailAlreadyRegistered, exists.reason)
        } finally {
            cloudBase.close()
        }
    }

    @Test
    fun loginCaseInsensitiveErrorsRateLimitAndSignupTokenExpiration() = runTest {
        val responses = listOf(
            HttpStatusCode.BadRequest to """{"error":"INVALID_USERNAME_OR_PASSWORD"}""",
            HttpStatusCode.BadRequest to """{"error":"captcha_required","error_code":4028}""",
            HttpStatusCode.BadRequest to """{"error":"invalid_verification_token"}""",
        ).iterator()
        val httpClient = HttpClient(
            MockEngine {
                val (code, body) = responses.next()
                respond(body, code)
            }
        )
        val cloudBase = CloudBaseClient("test-env") { httpClient }
        try {
            val api = CloudBaseAuth(cloudBase)
            assertFailsWith<AuthRejectedException> { api.login("user@example.com", "wrong") }
            val limited =
                assertFailsWith<AuthActionException> { api.login("user@example.com", "Pass1234") }
            assertEquals(AuthFailureReason.RateLimited, limited.reason)
            val expired = assertFailsWith<AuthActionException> {
                api.signUp(
                    "new@example.com",
                    "Pass1234",
                    "stale"
                )
            }
            assertEquals(AuthFailureReason.VerificationExpired, expired.reason)
        } finally {
            cloudBase.close()
        }
    }

    @Test
    fun mapsRealGatewayGrpcErrorsToActionReasons() = runTest {
        val responses = listOf(
            HttpStatusCode.BadRequest to """{"code":"INVALID_ARGUMENT","error":"invalid_argument","error_code":3,"error_description":"invalid SendVerificationCodeRequest.Email: value does not match regex"}""",
            HttpStatusCode.BadRequest to """{"code":"INVALID_ARGUMENT","error":"invalid_argument","error_code":3,"error_description":"无效的验证码%!(EXTRA string=verification code does not match the id)"}""",
            HttpStatusCode.BadRequest to """{"code":"INVALID_ARGUMENT","error":"invalid_argument","error_code":3,"error_description":"invalid SignUpRequest.Password: value does not match regex pattern \"^$|^.{4,60}$\""}""",
            HttpStatusCode.BadRequest to """{"code":"ALREADY_EXISTS","error":"already_exists","error_code":6,"error_description":"email already exists"}""",
            HttpStatusCode.BadRequest to """{"code":"INVALID_ARGUMENT","error":"invalid_argument","error_code":3,"error_description":"malformed jwt: oidc: malformed jwt, expected 3 parts got 1"}""",
            HttpStatusCode.BadRequest to """{"code":"INVALID_ARGUMENT","error":"invalid_argument","error_code":3,"error_description":"proto: invalid value for enum type: \"NON_USER\""}""",
        ).iterator()
        val httpClient = HttpClient(
            MockEngine {
                val (code, body) = responses.next()
                respond(body, code)
            }
        )
        val cloudBase = CloudBaseClient("test-env") { httpClient }
        try {
            val api = CloudBaseAuth(cloudBase)
            assertEquals(
                AuthFailureReason.InvalidEmail,
                assertFailsWith<AuthActionException> { api.sendSignupCode("bad") }.reason,
            )
            assertEquals(
                AuthFailureReason.InvalidVerificationCode,
                assertFailsWith<AuthActionException> { api.verifyCode("vid", "000000") }.reason,
            )
            assertEquals(
                AuthFailureReason.WeakPassword,
                assertFailsWith<AuthActionException> { api.signUp("a@b.com", "123", "tok") }.reason,
            )
            assertEquals(
                AuthFailureReason.EmailAlreadyRegistered,
                assertFailsWith<AuthActionException> { api.sendSignupCode("a@b.com") }.reason,
            )
            assertEquals(
                AuthFailureReason.VerificationExpired,
                assertFailsWith<AuthActionException> {
                    api.signUp(
                        "a@b.com",
                        "Pass1234",
                        "bad"
                    )
                }.reason,
            )
            // 未知的枚举参数错误不得误报为邮箱格式无效。
            assertFailsWith<AuthUnavailableException> { api.sendSignupCode("a@b.com") }
        } finally {
            cloudBase.close()
        }
    }

    @Test
    fun authRequestsSendCachedDeviceIdHeaderAndFunctionsDoNot() = runTest {
        val headersByPath = mutableListOf<Pair<String, String?>>()
        var providerCalls = 0
        val responses = listOf(
            """{"sub":"u-1","access_token":"a-1","refresh_token":"r-1","expires_in":7200}""",
            """{"sub":"u-1","access_token":"a-2","refresh_token":"r-2","expires_in":7200}""",
            """{"access":"ACTIVE","uid":"u-1","email":"user@example.com"}""",
        ).iterator()
        val httpClient = HttpClient(
            MockEngine { request ->
                headersByPath += request.url.encodedPath to request.headers["x-device-id"]
                respond(responses.next(), HttpStatusCode.OK)
            }
        )
        val cloudBase = CloudBaseClient(
            environment = "test-env",
            deviceIdProvider = {
                providerCalls++
                "dev-stable-001"
            },
        ) { httpClient }
        try {
            val api = CloudBaseAuth(cloudBase)
            val loggedIn = api.login("user@example.com", "secret")
            val refreshed = api.refresh(loggedIn.refreshToken)
            api.verifyAccess(refreshed)
            assertEquals(1, providerCalls)
            assertEquals(
                listOf(
                    "/auth/v1/signin" to "dev-stable-001",
                    "/auth/v1/token" to "dev-stable-001",
                    "/v1/functions/checkAccountAccess" to null,
                ),
                headersByPath,
            )
        } finally {
            cloudBase.close()
        }
    }
}

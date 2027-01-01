@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import kotlinx.cinterop.toKString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import platform.posix.getenv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

/** 仅在具备关键资产服务的应用沙箱使用随机环境别名，绝不读取当前开发环境。 */
class OhosSessionVaultTest {
    @Test
    fun coldStartRestoresOnlyMatchingProfileAndRotatesBeforeVerification() {
        val name = "test-${Uuid.random()}"
        val root = checkNotNull(getenv("TMPDIR")?.toKString())
        val vault = OhosSessionVault(name)
        val cache = OhosProfileSnapshotStorage(root, name)
        val parent = CoroutineScope(Dispatchers.Unconfined)
        val access = CompletableDeferred<String>()
        val api = object : AuthApi {
            override suspend fun login(email: String, password: String): AuthTokens = error("不应登录")

            override suspend fun refresh(refreshToken: String): AuthTokens {
                assertEquals("first", refreshToken)
                return AuthTokens("a", "short-lived", "second", 3600)
            }

            override suspend fun verifyAccess(tokens: AuthTokens) = access.await()
        }
        try {
            assertNull(vault.read())
            vault.saveSession(AuthTokens("a", "short-lived", "first", 3600))
            cache.write(encodeProfileCache(CachedProfile("a", "xiaoman@example.com", "小满")))
            assertNull(OhosSessionVault("$name-other").read())
            assertNull(OhosProfileSnapshotStorage(root, "$name-other").read())
            val account = AccountStore(
                parent, api, OhosSessionVault(name), Dispatchers.Unconfined,
                profileStorage = OhosProfileSnapshotStorage(root, name),
            )
            // 新实例只等待本机读取，刷新凭据轮换完毕，联网核验仍在等待。
            val key = assertNotNull(account.navigation.value.sessionKey)
            assertEquals("小满", account.state.value?.nickname)
            assertEquals(AccountAccess.Pending, account.state.value?.access)
            assertEquals("second", vault.readSession()?.refreshToken)
            assertFalse(checkNotNull(vault.read()).contains("short-lived"))
            access.complete("xiaoman@example.com")
            assertEquals(AccountAccess.Active, account.state.value?.access)
            assertEquals(key, account.navigation.value.sessionKey)
            account.signOut()
            assertNull(account.navigation.value.sessionKey)
            assertNull(vault.read())
            assertNull(cache.read())
        } finally {
            parent.cancel()
            vault.clear()
            cache.clear()
        }
    }

    @Test
    fun profileSnapshotReplacesOldDataAndRejectsOversizedWrites() {
        val root = checkNotNull(getenv("TMPDIR")?.toKString())
        val cache = OhosProfileSnapshotStorage(root, "test-${Uuid.random()}")
        try {
            assertNull(cache.read())
            cache.write("第一份资料")
            cache.write("新")
            assertEquals("新", cache.read())
            // 限制以 UTF-8 字节数计算，写入失败不能覆盖已有快照。
            assertFailsWith<IllegalArgumentException> { cache.write("满".repeat(MAX_PROFILE_SNAPSHOT_BYTES / 2)) }
            assertEquals("新", cache.read())
            cache.clear()
            assertNull(cache.read())
        } finally {
            cache.clear()
        }
    }

    @Test
    fun closingPasswordDialogStopsSubscriptionAndIgnoresLateInput() {
        val parent = CoroutineScope(Dispatchers.Unconfined)
        try {
            val store = ChangePasswordStore(parent, AccountSecurity(null) { null }, null)
            val states = mutableListOf<ChangePasswordState>()
            val subscription = observeChangePassword(store) { states += it }
            assertFalse(states.single().sent)
            subscription.cancel()
            store.submit("", "", "", "")
            assertEquals(1, states.size)
            observeChangePassword(store) { states += it }
            assertTrue(states.last().message.isNotEmpty())
            store.close()
            store.sendCode()
            assertEquals(2, states.size)
            assertEquals(states.last(), store.state.value)
        } finally {
            parent.cancel()
        }
    }
}

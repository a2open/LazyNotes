package com.lazynotes.shared.account

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals

/** 仅在显式提供临时测试账号的进程中运行，普通构建不访问云端。 */
class CloudBaseLiveTest {
    @Test
    fun loginAndRestoreFromRotatedCredentials() {
        val env = System.getenv("LAZYNOTES_TEST_ENV")
        val email = System.getenv("LAZYNOTES_TEST_EMAIL")
        val password = System.getenv("LAZYNOTES_TEST_PASSWORD")
        assumeTrue(!env.isNullOrBlank() && !email.isNullOrBlank() && !password.isNullOrBlank())
        runBlocking {
            val vault = object : SessionVault {
                private var saved: String? = null
                override fun read() = saved
                override fun write(value: String) { saved = value }
                override fun clear() { saved = null }
            }
            suspend fun AccountStore.awaitIdle() {
                val result = withTimeout(35_000) { operation.first { it != AccountOperation.Working } }
                assertEquals(AccountOperation.Idle, result)
            }
            val initial = buildAccountStore(this, requireNotNull(env), vault)
            val uid: String
            try {
                initial.awaitIdle()
                assertEquals(null, initial.signInInteractive(requireNotNull(email), requireNotNull(password)))
                initial.awaitIdle()
                uid = checkNotNull(initial.state.value).userId
            } finally {
                initial.close()
            }
            val restored = buildAccountStore(this, env, vault)
            try {
                restored.awaitIdle()
                assertEquals(uid, restored.state.value?.userId)
                assertEquals(AccountAccess.Active, restored.state.value?.access)
                restored.signOut()
                restored.awaitIdle()
                assertEquals(null, vault.read())
            } finally {
                restored.close()
            }
        }
    }
}

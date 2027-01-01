package com.lazynotes.shared.account

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteSpace
import com.lazynotes.shared.notes.RoomNoteRepository
import com.lazynotes.shared.notes.noteSpace
import com.lazynotes.shared.notes.ohosNotesBuilder
import com.lazynotes.shared.notes.openNotesDatabase
import com.lazynotes.shared.platform.observe
import com.lazynotes.shared.sync.GuestMergeCoordinator
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import platform.posix.getenv
import platform.posix.unlink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

/** 验证鸿蒙订阅边界，认证服务只使用可控制的内存替身。 */
class OhosAuthTest {
    @Test
    fun navigationStaysGuestUntilAccessIsVerified() {
        val parent = CoroutineScope(Dispatchers.Unconfined)
        val access = CompletableDeferred<String>()
        val vault = ProcessSessionVault()
        var logins = 0
        val api = object : AuthApi {
            override suspend fun login(email: String, password: String): AuthTokens {
                logins++
                return AuthTokens("test-id", "access", "refresh", 3600)
            }

            override suspend fun refresh(refreshToken: String): AuthTokens = error("无冷启动凭据")
            override suspend fun verifyAccess(tokens: AuthTokens) = access.await()
        }
        val account = AccountStore(parent, api, vault, Dispatchers.Unconfined)
        val store = AuthStore(parent, account)
        try {
            val states = mutableListOf<AuthState>()
            val subscription = observeAuth(store) { states += it }
            assertFalse(states.single().canSubmit)
            store.updateEmail("tester@example.com")
            store.updatePassword("Example123")
            assertTrue(states.last().canSubmit)
            store.submit()
            store.submit()
            assertEquals(1, logins)
            assertTrue(states.last().submitting)
            assertEquals(NoteSpace.Guest, account.state.value.noteSpace())
            assertNull(account.navigation.value.sessionKey)
            assertNull(vault.read())

            // 等待核验时切后台，账号会话仍应完成；恢复时仅交付最新快照。
            subscription.cancel()
            access.complete("tester@example.com")
            assertTrue(states.last().submitting)
            assertEquals(NoteSpace.Account("test-id"), account.state.value.noteSpace())
            assertEquals("test-id", vault.readSession()?.userId)
            assertEquals(account.state.value?.sessionKey, account.navigation.value.sessionKey)
            states.clear()
            observeAuth(store) { states += it }
            assertFalse(states.single().submitting)
            store.close()
            store.updatePassword("ignored")
            assertEquals(1, states.size)
        } finally {
            parent.cancel()
        }
    }

    @Test
    fun unconfiguredBuildDoesNotEnableSubmission() {
        val parent = CoroutineScope(Dispatchers.Unconfined)
        try {
            val account = buildAccountStore(parent, "", ProcessSessionVault()) {
                error("游客不应初始化网络引擎")
            }
            val store = AuthStore(parent, account)
            assertTrue(account.isSessionReady)
            assertFalse(account.isConfigured)
            store.updateEmail("tester@example.com")
            store.updatePassword("Example123")
            assertFalse(store.snapshot.canSubmit)
            store.switchMode()
            assertFalse(store.snapshot.canSendCode)
        } finally {
            parent.cancel()
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun guestMergeDialogFlowCoversDismissConfirmAndCleanup() {
        val root = getenv("TMPDIR")?.toKString()?.takeIf { it.startsWith('/') } ?: "/data/local/tmp"
        val path = "$root/lazynotes-auth-merge-${Uuid.random()}.db"
        val db = openNotesDatabase(ohosNotesBuilder(path))
        val parent = CoroutineScope(Dispatchers.Unconfined)
        val vault = ProcessSessionVault()
        val api = object : AuthApi {
            override suspend fun login(email: String, password: String): AuthTokens =
                AuthTokens(email.substringBefore('@'), "access-$email", "refresh-$email", 3600)

            override suspend fun refresh(refreshToken: String): AuthTokens = error("无冷启动凭据")
            override suspend fun verifyAccess(tokens: AuthTokens) = "${tokens.userId}@example.com"
        }
        val account = AccountStore(
            parent = parent,
            authApi = api,
            vault = vault,
            ioDispatcher = Dispatchers.Unconfined,
            openMerge = { session -> GuestMergeCoordinator(db, session) },
        )
        try {
            runBlocking {
                val guest = RoomNoteRepository(db, NoteSpace.Guest)
                guest.insert(Note("g1", "游客待合并", 100), listOf("备忘"))

                val dialogs = mutableListOf<GuestMergeDialogState?>()
                val subscription = account.guestMergeDialog.observe(parent) { dialogs += it }
                assertNull(dialogs.last())

                // 首次登录账号 A：弹出游客合并确认，选择暂不合并保留游客笔记。
                assertNull(account.signInInteractive("alpha@example.com", "Example123"))
                val firstPrompt = account.guestMergeDialog.first { it != null }
                assertEquals("alpha@example.com", firstPrompt?.email)
                assertEquals(1, firstPrompt?.noteCount)
                account.dismissGuestMerge()
                assertNull(account.guestMergeDialog.first { it == null })
                assertEquals(1, guest.observeTimeline().first().size)
                assertTrue(RoomNoteRepository(db, NoteSpace.Account("alpha")).observeTimeline().first().isEmpty())

                // 退出后重新登录账号 B：确认合并并清空游客空间。
                account.signOut()
                assertNull(account.signInInteractive("beta@example.com", "Example123"))
                assertEquals("beta@example.com", account.guestMergeDialog.first { it != null }?.email)
                account.confirmGuestMerge()
                assertNull(account.guestMergeDialog.first { it == null })
                assertTrue(guest.observeTimeline().first().isEmpty())
                assertEquals(
                    listOf("游客待合并"),
                    RoomNoteRepository(db, NoteSpace.Account("beta")).observeTimeline().first().map { it.body },
                )

                assertNull(dialogs.last())
                subscription.cancel()
            }
        } finally {
            parent.cancel()
            db.close()
            for (suffix in listOf("", "-wal", "-shm", "-journal")) unlink(path + suffix)
        }
    }
}

private class ProcessSessionVault : SessionVault {
    private var session: String? = null

    override fun read(): String? = session

    override fun write(value: String) {
        session = value
    }

    override fun clear() {
        session = null
    }
}

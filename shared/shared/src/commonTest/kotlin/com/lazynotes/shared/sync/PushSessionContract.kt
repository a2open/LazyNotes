package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.account.AccountSync
import com.lazynotes.shared.account.AuthRejectedException
import com.lazynotes.shared.account.AuthTokens
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeout
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 续期与旧请求交错，旧令牌的拒绝不得终止新令牌，切号后 B 只能处理自己的队列。 */
internal suspend fun NoteRepositoryContract.pushSession() = openDatabase { db ->
    val session = AccountSession()
    val a = session.start("a")
    val old = AuthTokens("a", "old", "refresh", 300)
    val active = MutableStateFlow(old)
    val first = CompletableDeferred<Unit>()
    val reject = CompletableDeferred<Unit>()
    val calls = mutableListOf<String>()
    val repoA = RoomSyncRepository(db, NoteSpace.Account("a"))
    val repoB = RoomSyncRepository(db, NoteSpace.Account("b"))
    for (uid in listOf("a", "b")) {
        RoomNoteRepository(db, NoteSpace.Account(uid)).insert(Note("n", uid, 1))
    }
    val uploads = AccountSync(
        session, { RoomSyncRepository(db, it) }, { active.value },
        send = { token, op ->
            calls += token.accessToken
            check(op.spaceId == "account:" + token.userId)
            if (token === old) {
                first.complete(Unit)
                reject.await()
                throw AuthRejectedException()
            }
            PushReceipt(1, false)
        },
        revoke = { session.onAccessChecked(it, AccountAccess.ReauthenticationRequired) },
        refresh = {},
    )
    coroutineScope {
        val job = uploads.start(this)
        try {
            session.onAccessChecked(a, AccountAccess.Active, "a")
            withTimeout(10_000) {
                first.await()
                active.value = AuthTokens("a", "renewed", "refresh", 300)
                reject.complete(Unit)
                repoA.observeFailedCount().first { it == 1 }
                session.sync.first { it == a to SyncPhase.Failed }
                val notesA = RoomNoteRepository(db, NoteSpace.Account("a"))
                assertEquals(setOf("n"), notesA.observeFailedNotes().first())
                assertTrue(
                    RoomNoteRepository(db, NoteSpace.Account("b")).observeFailedNotes()
                        .first()
                        .isEmpty()
                )
                uploads.requestSync()
                repoA.observeHead().first { it == null }
                session.sync.first { it == a to SyncPhase.Idle }
                assertTrue(notesA.observeFailedNotes().first().isEmpty())
                assertEquals(AccountAccess.Active, session.state.value?.access)
                assertEquals(1, repoB.listPendingOperations().size)
                val b = session.start("b")
                active.value = AuthTokens("b", "other", "refresh", 300)
                session.onAccessChecked(b, AccountAccess.Active, "b")
                repoB.observeHead().first { it == null }
            }
        } finally {
            job.cancelAndJoin()
        }
    }
    assertEquals(listOf("old", "renewed", "other"), calls)
    assertTrue(repoA.listOperations().isEmpty())
}

/** A 在发送中切到 B，B 必须等待旧发送取消。重新登录 A 后重放同一操作。 */
internal suspend fun NoteRepositoryContract.pushSwitchInFlight() = openDatabase { db ->
    val session = AccountSession()
    val active = MutableStateFlow<AuthTokens?>(null)
    fun login(uid: String) {
        val owner = session.start(uid)
        active.value = AuthTokens(uid, uid, "refresh", 300)
        session.onAccessChecked(owner, AccountAccess.Active, uid)
    }

    val a = NoteSpace.Account("a")
    val b = NoteSpace.Account("b")
    val repoA = RoomSyncRepository(db, a)
    val repoB = RoomSyncRepository(db, b)
    RoomNoteRepository(db, a).insert(Note("n", "甲", 1))
    RoomNoteRepository(db, b).insert(Note("n", "乙", 1))
    val original = repoA.listOperations().single().opId
    val started = CompletableDeferred<Unit>()
    val cancelled = CompletableDeferred<Unit>()
    val uploads = AccountSync(
        session, { RoomSyncRepository(db, it) }, { active.value },
        send = { token, op ->
            assertEquals(NoteSpace.Account(token.userId).spaceId, op.spaceId)
            if (token.userId == "a") {
                assertEquals(original, op.opId)
                if (started.complete(Unit)) {
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled.complete(Unit)
                    }
                }
            } else {
                assertTrue(cancelled.isCompleted)
            }
            PushReceipt(1, false)
        },
        revoke = { error("切号不应触发认证拒绝") }, refresh = {},
    )
    withTimeout(10_000) {
        val job = uploads.start(this)
        try {
            login("a")
            started.await()
            login("b")
            repoB.observeHead().first { it == null }
            assertEquals(original, repoA.listOperations().single().opId)
            login("a")
            repoA.observeHead().first { it == null }
        } finally {
            job.cancelAndJoin()
        }
    }
}

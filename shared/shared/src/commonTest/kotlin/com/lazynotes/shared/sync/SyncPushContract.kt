package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 先断网，再模拟云端已提交而客户端在回执前退出。重启后仍从同一个操作开始。 */
internal suspend fun NoteRepositoryContract.pushRecovery() {
    val space = NoteSpace.Account("push-a")
    lateinit var ids: List<String>
    openDatabase { db ->
        val notes = RoomNoteRepository(db, space)
        val repo = RoomSyncRepository(db, space)
        notes.insert(Note("n", "初稿", 1))
        notes.edit("n", "新稿", 2)
        ids = repo.listOperations().map { it.opId }
        val committed = CompletableDeferred<Unit>()
        val sent = mutableListOf<String>()
        val worker = SyncWorker(repo) { op ->
            sent += op.opId
            if (sent.size == 1) error("断网")
            committed.complete(Unit)
            awaitCancellation()
        }
        coroutineScope {
            val job = launch { worker.run() }
            try {
                withTimeout(10_000) { repo.observeFailedCount().first { it == 1 } }
                repeat(20) { worker.requestSync() }
                withTimeout(10_000) { committed.await() }
            } finally {
                job.cancelAndJoin()
            }
        }
        assertEquals(listOf(ids.first(), ids.first()), sent)
        assertEquals(SyncOpStatus.IN_FLIGHT, repo.listOperations().first().status)
    }
    openDatabase { db ->
        val repo = RoomSyncRepository(db, space)
        val sent = mutableListOf<String>()
        val worker = SyncWorker(repo) { op ->
            sent += op.opId
            PushReceipt(ids.indexOf(op.opId) + 1L, false)
        }
        coroutineScope {
            val job = launch { worker.run() }
            try {
                withTimeout(10_000) { repo.observeHead().first { it == null } }
            } finally {
                job.cancelAndJoin()
            }
        }
        assertEquals(ids, sent)
        assertTrue(repo.listOperations().isEmpty())
    }
}

/** 新写入自动唤醒；在途编辑被删除替换后，旧回执不能移除删除操作。 */
internal suspend fun NoteRepositoryContract.pushOrdering() = openDatabase { db ->
    val space = NoteSpace.Account("push-b")
    val notes = RoomNoteRepository(db, space)
    val repo = RoomSyncRepository(db, space)
    val started = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    val actions = mutableListOf<String>()
    val worker = SyncWorker(repo) { op ->
        actions += op.action
        if (actions.size == 1) {
            started.complete(Unit)
            release.await()
        }
        PushReceipt(actions.size.toLong(), op.action == SyncAction.DELETE || op.entityId == "remote")
    }
    coroutineScope {
        val job = launch { worker.run() }
        try {
            notes.insert(Note("n", "正文", 1))
            withTimeout(10_000) { started.await() }
            repeat(30) { worker.requestSync() }
            assertTrue(notes.delete("n"))
            notes.insert(Note("remote", "远端已删除", 2))
            release.complete(Unit)
            withTimeout(10_000) { repo.observeHead().first { it == null } }
        } finally {
            job.cancelAndJoin()
        }
    }
    assertEquals(listOf("UPSERT", "DELETE", "UPSERT"), actions)
    assertEquals(2L, repo.findTombstone("NOTE", "n")?.serverSeq)
    assertEquals(3L, repo.findTombstone("NOTE", "remote")?.serverSeq)
    assertTrue(notes.observeTimeline().first().isEmpty())
}

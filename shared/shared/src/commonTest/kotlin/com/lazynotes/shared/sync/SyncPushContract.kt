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
        PushReceipt(
            actions.size.toLong(),
            op.action == SyncAction.DELETE || op.entityId == "remote"
        )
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

/** 拒绝标签后只发送独立笔记。重开数据库后，新增笔记和修正操作都能唤醒消费者。 */
internal suspend fun NoteRepositoryContract.pushIsolation() {
    val space = NoteSpace.Account("isolation")
    lateinit var tagId: String
    openDatabase { db ->
        val notes = RoomNoteRepository(db, space)
        val repo = RoomSyncRepository(db, space)
        notes.insert(Note("a", "关联", 1), listOf("原名"))
        notes.insert(Note("b", "独立", 2))
        val tag = repo.listOperations().first()
        tagId = tag.entityId
        val sent = mutableListOf<String>()
        val idle = CompletableDeferred<Unit>()
        val worker = SyncWorker(
            repo,
            report = { if (it == SyncPhase.ContentRejected) idle.complete(Unit) }
        ) { op ->
            sent += op.entityId
            if (op.opId == tag.opId) throw PushRejectedException(PushRejection.CONTENT_REJECTED)
            PushReceipt(1, false)
        }
        coroutineScope {
            val job = launch { worker.run() }
            try {
                withTimeout(10_000) { idle.await() }
            } finally {
                job.cancelAndJoin()
            }
        }
        assertEquals(setOf("a"), notes.observeFailedNotes().first())
        assertEquals(listOf(tagId, "b"), sent)
        assertEquals(
            listOf(SyncOpStatus.REJECTED, SyncOpStatus.PENDING),
            repo.listOperations().map { it.status }
        )
    }
    openDatabase { db ->
        val notes = RoomNoteRepository(db, space)
        val repo = RoomSyncRepository(db, space)
        val sent = mutableListOf<String>()
        val idle = CompletableDeferred<Unit>()
        val uploaded = CompletableDeferred<Unit>()
        val worker = SyncWorker(
            repo,
            report = { if (it == SyncPhase.ContentRejected) idle.complete(Unit) }
        ) { op ->
            sent += op.entityId
            if (op.entityId == "c") uploaded.complete(Unit)
            PushReceipt(sent.size + 1L, false)
        }
        coroutineScope {
            val job = launch { worker.run() }
            try {
                withTimeout(10_000) {
                    idle.await()
                    worker.requestSync()
                    notes.insert(Note("c", "新增", 3))
                    uploaded.await()
                    assertEquals(TagResult.Saved, notes.renameTag(tagId, "新名"))
                    repo.observeHead().first { it == null }
                }
            } finally {
                job.cancelAndJoin()
            }
        }
        assertTrue(notes.observeFailedNotes().first().isEmpty())
        assertEquals(listOf("c", tagId, "a"), sent)
    }
}

/** 拒绝期间无关页可拉取，冲突页不推进。切号不能接管，删除标签后首次上传不得携带悬空引用。 */
internal suspend fun NoteRepositoryContract.rejectedTagDeletion() = openDatabase { db ->
    val space = NoteSpace.Account("reject-delete")
    val notes = RoomNoteRepository(db, space)
    val repo = RoomSyncRepository(db, space)
    notes.insert(Note("a", "待同步", 1), listOf("标签"))
    val tag = checkNotNull(repo.claimHead())
    repo.markRejected(tag.opId, PushRejection.OP_ID_CONFLICT)
    assertEquals(PushRejection.OP_ID_CONFLICT, repo.rejection())
    val other = RoomSyncRepository(db, NoteSpace.Account("other"))
    assertTrue(other.claimHead() == null)
    assertTrue(other.rejection() == null)
    assertTrue(repo.claimHead() == null)
    repo.receivePage(null, PullPage(listOf(noteRow(1, "remote"))))
    val cursor = checkNotNull(repo.loadCursor())
    assertEquals(1L, cursor.lastServerSeq)
    assertTrue(!repo.receivePage(cursor, PullPage(listOf(noteRow(2, "a")))))
    assertEquals(cursor, repo.loadCursor())
    assertEquals(TagResult.Saved, notes.deleteTag(tag.entityId, 1))
    val first = checkNotNull(repo.claimHead())
    assertEquals("a", first.entityId)
    assertTrue(SyncPayloadCodec.decodeNote(checkNotNull(first.payloadJson)).tagIds.isEmpty())
    repo.markFailed(first.opId)
    val retry = checkNotNull(repo.claimHead())
    assertEquals(first.opId, retry.opId)
    assertEquals(first.payloadJson, retry.payloadJson)
    repo.acknowledgeOperation(first.opId, 3)
    assertEquals(SyncAction.DELETE, repo.claimHead()?.action)
}

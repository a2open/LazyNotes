package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import kotlin.test.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

internal fun noteRow(seq: Long, id: String, vararg tags: String) =
    RemoteChange(seq, "NOTE", id, false, "版本$seq", 1, seq, tags.toList())

internal fun tagRow(seq: Long, id: String, name: String) =
    RemoteChange(seq, "TAG", id, false, name = name)

/** 在分页边界重开库。补充标签不推进游标，旧页重放不覆盖改名，标签删除只清关联。 */
internal suspend fun NoteRepositoryContract.pullPages() {
    val account = NoteSpace.Account("pages")
    val first = PullPage(
        listOf(noteRow(1, "n", "t2", "t1")),
        listOf(tagRow(3, "t1", "一"), tagRow(2, "t2", "二")), hasMore = true,
    )
    openDatabase { db ->
        val repo = RoomSyncRepository(db, account)
        assertTrue(repo.receivePage(null, first))
        assertEquals(PullKey(1, "NOTE", "n"), repo.loadCursor()?.pullKey())
    }
    openDatabase { db ->
        val repo = RoomSyncRepository(db, account)
        val notes = RoomNoteRepository(db, account)
        assertEquals(listOf("二", "一"), notes.noteTags("n")?.map { it.name })
        val second = PullPage(listOf(tagRow(2, "t2", "二"), tagRow(3, "t1", "一")))
        repo.receivePage(repo.loadCursor(), second)
        repo.receivePage(repo.loadCursor(), PullPage(listOf(tagRow(4, "t1", "改名"))))
        assertFalse(repo.receivePage(null, first))
        assertEquals(listOf("二", "改名"), notes.noteTags("n")?.map { it.name })
        repo.receivePage(repo.loadCursor(), PullPage(listOf(RemoteChange(5, "TAG", "t2", true))))
        assertEquals(listOf("改名"), notes.noteTags("n")?.map { it.name })
        repo.receivePage(repo.loadCursor(), PullPage(listOf(noteRow(6, "n", "t2", "t1"))))
        assertEquals(listOf("改名"), notes.noteTags("n")?.map { it.name })
        assertEquals("版本6", notes.observeTimeline().first().single().body)
        assertTrue(repo.listOperations().isEmpty())
        assertTrue(db.noteDao().timeline(GUEST_SPACE_ID).isEmpty())
    }
}

/** 缺少引用和乱序页全部回滚。请求在途产生本地编辑时保留输入，远端删除除外。 */
internal suspend fun NoteRepositoryContract.pullConflicts() = openDatabase { db ->
    val account = NoteSpace.Account("conflicts")
    val repo = RoomSyncRepository(db, account)
    val notes = RoomNoteRepository(db, account)
    assertFailsWith<IllegalStateException> {
        repo.receivePage(null, PullPage(listOf(noteRow(1, "n"), noteRow(2, "other", "missing"))))
    }
    assertFailsWith<IllegalArgumentException> {
        repo.receivePage(null, PullPage(listOf(noteRow(2, "n"), noteRow(1, "other"))))
    }
    // 整页复核正文与标签。异常项前的合法记录也要回滚，游标不得前进。
    for (invalid in listOf(
        noteRow(2, "other").copy(body = "\uFEFF"),
        noteRow(2, "other").copy(body = "文".repeat(1001)),
        noteRow(2, "other", "t", "t"),
        tagRow(2, "t", "wo\uFEFFrk"),
    )) {
        assertFailsWith<IllegalArgumentException> {
            repo.receivePage(null, PullPage(listOf(noteRow(1, "n"), invalid)))
        }
    }
    assertNull(repo.loadCursor())
    assertTrue(notes.observeTimeline().first().isEmpty())
    repo.receivePage(null, PullPage(listOf(noteRow(1, "n"))))
    val cursor = repo.loadCursor()
    assertTrue(notes.edit("n", "本地", 2))
    assertFalse(repo.receivePage(cursor, PullPage(listOf(noteRow(3, "n")))))
    assertEquals(cursor, repo.loadCursor())
    assertEquals("本地", notes.observeTimeline().first().single().body)
    assertEquals(1, repo.listOperations().size)
    repo.receivePage(cursor, PullPage(listOf(RemoteChange(4, "NOTE", "n", true))))
    assertTrue(repo.listOperations().isEmpty())
    assertTrue(notes.observeTimeline().first().isEmpty())
    assertTrue(repo.receivePage(repo.loadCursor(), PullPage(emptyList(), reset = true)))
    assertNull(repo.loadCursor())
    repo.receivePage(null, PullPage(listOf(noteRow(1, "n"))))
    assertTrue(notes.observeTimeline().first().isEmpty())
    assertEquals(4L, repo.findTombstone("NOTE", "n")?.serverSeq)
}

/** 空队列也会拉取。第一页网络请求期间新增笔记，下一页前先发本地修改。 */
internal suspend fun NoteRepositoryContract.pullScheduling() = openDatabase { db ->
    val account = NoteSpace.Account("worker")
    val repo = RoomSyncRepository(db, account)
    val notes = RoomNoteRepository(db, account)
    val calls = mutableListOf<String>()
    val done = CompletableDeferred<Unit>()
    val worker = SyncWorker(
        repo,
        pull = { cursor ->
            calls += "pull"
            if (cursor == null) {
                notes.insert(Note("local", "本地", 2))
                PullPage(listOf(noteRow(1, "remote")), hasMore = true)
            } else {
                assertEquals(PullKey(1, "NOTE", "remote"), cursor)
                // 第二页第一次请求中断。重新拉取必须仍从已提交的第一页继续。
                if (calls.size == 3) error("模拟断网")
                done.complete(Unit)
                PullPage(emptyList())
            }
        }
    ) {
        assertEquals("local", it.entityId)
        calls += "push"
        PushReceipt(2, false)
    }
    coroutineScope {
        val job = launch { worker.run() }
        try {
            withTimeout(10_000) { done.await() }
        } finally {
            job.cancelAndJoin()
        }
    }
    assertEquals(listOf("pull", "push", "pull", "pull"), calls.take(4))
    assertEquals(2, notes.observeTimeline().first().size)
    assertTrue(repo.listOperations().isEmpty())
}

/** 两个隔离空间模拟两台设备，较慢时钟的编辑最后成功。删除后重拉旧页不能恢复关联。 */
internal suspend fun NoteRepositoryContract.pullClockSkew() = openDatabase { db ->
    val devices = listOf(NoteSpace.Account("fast"), NoteSpace.Account("slow"))
    val initial = PullPage(listOf(tagRow(1, "t", "工作"), noteRow(2, "n", "t")))
    val winner = noteRow(4, "n", "t").copy(body = "慢钟", updatedAtMs = 100)
    for ((index, space) in devices.withIndex()) {
        val sync = RoomSyncRepository(db, space)
        val notes = RoomNoteRepository(db, space)
        assertFalse(sync.receivePage(null, initial))
        assertEquals(2L, sync.loadCursor()?.lastServerSeq)
        assertTrue(
            notes.edit(
                "n",
                if (index == 0) "快钟" else "慢钟",
                if (index == 0) 9000L else 100L
            )
        )
        val op = checkNotNull(sync.claimHead())
        sync.acknowledgeOperation(op.opId, 3L + index)
    }
    for (space in devices) {
        val sync = RoomSyncRepository(db, space)
        val notes = RoomNoteRepository(db, space)
        assertFalse(sync.receivePage(sync.loadCursor(), PullPage(listOf(winner))))
        assertEquals(4L, sync.loadCursor()?.lastServerSeq)
        assertEquals("慢钟", notes.observeTimeline().first().single().body)
        assertEquals(listOf("t"), db.noteDao().tagIdsForNote(space.spaceId, "n"))
        assertFalse(
            sync.receivePage(
                sync.loadCursor(),
                PullPage(listOf(RemoteChange(5, "NOTE", "n", true)))
            )
        )
        assertTrue(sync.receivePage(sync.loadCursor(), PullPage(emptyList(), reset = true)))
        assertFalse(sync.receivePage(null, initial))
        assertFalse(sync.receivePage(sync.loadCursor(), PullPage(listOf(winner))))
        assertEquals(4L, sync.loadCursor()?.lastServerSeq)
        assertEquals(5L, sync.findTombstone("NOTE", "n")?.serverSeq)
        assertTrue(notes.observeTimeline().first().isEmpty())
        assertTrue(db.noteDao().tagIdsForNote(space.spaceId, "n").isEmpty())
        assertTrue(sync.listOperations().isEmpty())
    }
}

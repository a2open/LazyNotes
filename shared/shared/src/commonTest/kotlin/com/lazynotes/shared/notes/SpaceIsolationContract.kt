package com.lazynotes.shared.notes

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// 03.2：游客、账号 A、账号 B 在同一数据库中共存同名标签、相同笔记 ID 与相同关键词，读写统计检索严格隔离。
internal suspend fun NoteRepositoryContract.spaceIsolation() = openDatabase { db ->
    val guest = RoomNoteRepository(db, NoteSpace.Guest)
    val a = NoteSpace.Account("uid-a")
    val b = NoteSpace.Account("uid-b")
    val accountA = RoomNoteRepository(db, a)
    val accountB = RoomNoteRepository(db, b)

    val sharedId = "note-shared-id"
    guest.insert(Note(sharedId, "共同关键词 游客原文", 100), listOf("工作", "灵感"))
    accountA.insert(Note(sharedId, "共同关键词 账号A原文", 200), listOf("工作"))
    accountB.insert(Note(sharedId, "共同关键词 账号B原文", 300), listOf("work", "生活"))

    // 时间线、标签管理、空间统计与关键词检索均按空间严格隔离。
    assertEquals(listOf("共同关键词 游客原文"), guest.observeTimeline().first().map { it.body })
    assertEquals(listOf("共同关键词 账号A原文"), accountA.observeTimeline().first().map { it.body })
    assertEquals(listOf("共同关键词 账号B原文"), accountB.observeTimeline().first().map { it.body })

    assertEquals(SpaceCounts(1, 2), guest.observeCounts().first())
    assertEquals(SpaceCounts(1, 1), accountA.observeCounts().first())
    assertEquals(SpaceCounts(1, 2), accountB.observeCounts().first())

    assertEquals(listOf("共同关键词 账号A原文"), accountA.search(NoteQuery("共同关键词")).first().map { it.body })
    assertEquals(listOf("共同关键词 账号B原文"), accountB.search(NoteQuery("共同关键词")).first().map { it.body })

    // 跨空间拿其他空间的标签 ID 替换或改名/删除必须被拒绝，且不能破坏原空间数据。
    val tagB = accountB.observeTags().first().single { it.name == "生活" }
    assertEquals(TagResult.MissingTag, accountA.renameTag(tagB.id, "入侵"))
    assertEquals(TagResult.MissingTag, accountA.deleteTag(tagB.id, 1))
    assertEquals(TagResult.MissingTag, accountA.replaceTags(sharedId, listOf(TagChoice.Existing(tagB.id))))

    // 修改和删除账号 A 的同名 ID 笔记不会影响游客与账号 B。
    assertTrue(accountA.edit(sharedId, "账号A修改后", 250))
    assertEquals("共同关键词 游客原文", guest.observeTimeline().first().single().body)
    assertEquals("共同关键词 账号B原文", accountB.observeTimeline().first().single().body)

    // 这里只验证显式取消后的订阅行为。自动切换与缓存失效待会话接入后验证。
    coroutineScope {
        val eventsA = Channel<List<Note>>(Channel.CONFLATED)
        val jobA = launch { accountA.observeTimeline().collect { eventsA.send(it) } }
        while (eventsA.receive().single().body != "账号A修改后") {}
        jobA.cancelAndJoin()
        accountA.insert(Note("a-2", "切号后写入A", 400))
        assertTrue(eventsA.tryReceive().isFailure)
        assertEquals(1, accountB.observeTimeline().first().size)
    }

    // 清空账号 A 空间（注销清理场景）仅清空 A 的数据与同步队列，游客与账号 B 完好无损。
    verifyAccountCleanup(db, a, b)
    assertTrue(accountA.observeTimeline().first().isEmpty())
    assertNull(accountA.noteTags(sharedId))
    assertEquals(1, guest.observeTimeline().first().size)
    assertEquals(1, accountB.observeTimeline().first().size)
    assertFalse(accountB.observeTags().first().isEmpty())
}

private suspend fun verifyAccountCleanup(db: NotesDatabase, a: NoteSpace.Account, b: NoteSpace.Account) {
    for (space in listOf(a, b)) {
        val repo = RoomNoteRepository(db, space)
        repo.insert(Note("removed", "待删除", 500))
        assertTrue(repo.delete("removed"))
        val sync = RoomSyncRepository(db, space)
        val id = space.spaceId
        sync.createMergeBatch(id, listOf(MergeItemEntity(id, "source-$id", "target", 1L)))
        sync.applyPullPage(SyncCursorEntity(id, 10L, updatedAtMs = 600L)) { _, _, _ -> }
    }
    val syncA = RoomSyncRepository(db, a)
    val syncB = RoomSyncRepository(db, b)
    val operationsB = syncB.listOperations()
    db.clearAccountSpace(a)
    assertTrue(syncA.listOperations().isEmpty())
    assertFalse(syncA.isTombstoned(SyncEntityType.NOTE, "removed"))
    assertTrue(syncA.activeMergeBatches().isEmpty())
    assertFalse(syncA.isSourceLockedByMerge("source-${a.spaceId}"))
    assertNull(syncA.loadCursor())
    assertEquals(operationsB, syncB.listOperations())
    assertTrue(syncB.isTombstoned(SyncEntityType.NOTE, "removed"))
    assertEquals(b.spaceId, syncB.activeMergeBatches().single().batchId)
    assertTrue(syncB.isSourceLockedByMerge("source-${b.spaceId}"))
    assertEquals(10L, syncB.loadCursor()?.lastServerSeq)
}

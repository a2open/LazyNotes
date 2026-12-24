package com.lazynotes.shared.notes

import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// 03.3：游客写入不生成上传任务；账号新增/编辑/改标签/删除/管理标签在同一事务登记操作与修订号，异常全量回滚。
internal suspend fun NoteRepositoryContract.transactionalSyncQueue() {
    val spaceA = NoteSpace.Account("uid-a")
    var clock = 1000L
    var opSeq = 0
    val nextOp = { "op-${++opSeq}" }

    // 1. 游客写入不产生任何 sync_operations 或 sync_tombstones。
    openDatabase { db ->
        val guest = RoomNoteRepository(db, NoteSpace.Guest, now = { ++clock }, newOpId = nextOp)
        guest.insert(Note("g-1", "游客笔记", 100), listOf("本地"))
        guest.edit("g-1", "游客修改", 200)
        // 游客换标签后，合并时冻结的修订号应失效，但不改变正文编辑时间或生成上传任务。
        assertEquals(TagResult.Saved, guest.replaceTags("g-1", listOf(TagChoice.New("新标签"))))
        val changed = assertNotNull(db.noteDao().findNote(GUEST_SPACE_ID, "g-1"))
        assertEquals(3L, changed.localRev)
        assertEquals(200L, changed.updatedAtMs)
        guest.delete("g-1")
        assertTrue(db.syncDao().listOperations(NoteSpace.Guest.spaceId).isEmpty())
        assertFalse(db.syncDao().isTombstoned(NoteSpace.Guest.spaceId, SyncEntityType.NOTE, "g-1"))
    }

    // 2. 账号新增、编辑、替换标签与删除均在同一事务内登记操作与递增修订号。
    openDatabase { db ->
        val repo = RoomNoteRepository(db, spaceA, now = { ++clock }, newOpId = nextOp)
        val sync = RoomSyncRepository(db, spaceA, now = { ++clock })

        repo.insert(Note("n-1", "初稿", 100), listOf("工作"))
        val afterInsert = sync.listOperations()
        assertEquals(2, afterInsert.size)
        assertEquals(SyncEntityType.TAG, afterInsert[0].entityType)
        assertEquals(SyncAction.UPSERT, afterInsert[0].action)
        assertEquals(SyncEntityType.NOTE, afterInsert[1].entityType)
        assertEquals(1L, afterInsert[1].localRev)
        assertEquals("初稿", SyncPayloadCodec.decodeNote(afterInsert[1].payloadJson!!).body)

        // 连续编辑生成新 opId 且递增 localRev；确认旧 opId 不会误删新修订操作。
        assertTrue(repo.edit("n-1", "修订2", 200))
        val noteOps = sync.operationsForEntity(SyncEntityType.NOTE, "n-1")
        assertEquals(2, noteOps.size)
        assertEquals(listOf(1L, 2L), noteOps.map { it.localRev })
        assertTrue(noteOps[0].opId != noteOps[1].opId)

        assertTrue(sync.acknowledgeOperation(noteOps[0].opId))
        val remainingAfterOldAck = sync.operationsForEntity(SyncEntityType.NOTE, "n-1")
        assertEquals(1, remainingAfterOldAck.size)
        assertEquals(2L, remainingAfterOldAck.single().localRev)

        // 账号空间换标签同样递增修订号并保留正文编辑时间；且局部清理不误删分页拉取中暂未关联的远端标签。
        sync.applyPullPage(SyncCursorEntity(spaceA.spaceId, 5L, SyncEntityType.TAG, "t-remote", 210L)) { noteDao, _, sid ->
            noteDao.insertTag(TagEntity(sid, "t-remote", "待关联远端标签", "待关联远端标签"))
        }
        assertEquals(TagResult.Saved, repo.replaceTags("n-1", listOf(TagChoice.New("换新"))))
        val afterTagChange = assertNotNull(db.noteDao().findNote(spaceA.spaceId, "n-1"))
        assertEquals(3L, afterTagChange.localRev)
        assertEquals(200L, afterTagChange.updatedAtMs)
        assertNotNull(db.noteDao().findTagEntity(spaceA.spaceId, "t-remote"))
        assertFalse(sync.isTombstoned(SyncEntityType.TAG, "t-remote"))

        // 删除也清除发送中的旧正文，旧回执不能移除 DELETE。
        val latestNoteOp = sync.operationsForEntity(SyncEntityType.NOTE, "n-1").last()
        val oldId = latestNoteOp.opId
        assertTrue(sync.markInFlight(oldId))
        assertFalse(sync.markInFlight(oldId))
        assertTrue(repo.delete("n-1"))
        assertFalse(sync.acknowledgeOperation(oldId))
        assertTrue(sync.isTombstoned(SyncEntityType.NOTE, "n-1"))
        assertNotNull(db.noteDao().findTagEntity(spaceA.spaceId, "t-remote"))
        val afterDelete = sync.operationsForEntity(SyncEntityType.NOTE, "n-1")
        assertEquals(1, afterDelete.size)
        assertEquals(SyncAction.DELETE, afterDelete.single().action)
        assertNull(afterDelete.single().payloadJson)
        // 已删除笔记不能通过本地再次插入或编辑复活。
        assertFalse(repo.edit("n-1", "复活尝试", 300))
        assertFailsWith<IllegalStateException> { repo.insert(Note("n-1", "复活尝试", 300)) }
    }

    // 3. 写入后入队前注入数据库故障：整笔事务全量回滚，不留半成品笔记和标签。
    raw {
        execSQL(
            """CREATE TRIGGER fail_enqueue BEFORE INSERT ON sync_operations
               WHEN NEW.entity_id = 'n-rollback'
               BEGIN SELECT RAISE(ABORT, 'injected enqueue failure'); END""",
        )
    }
    openDatabase { db ->
        val repo = RoomNoteRepository(db, spaceA, now = { ++clock }, newOpId = nextOp)
        val sync = RoomSyncRepository(db, spaceA, now = { ++clock })
        assertFailsWith<Exception> {
            repo.insert(Note("n-rollback", "应该整体回滚", 400), listOf("孤儿标签"))
        }
        assertTrue(repo.observeTimeline().first().none { it.id == "n-rollback" })
        assertTrue(repo.observeTags().first().none { it.name == "孤儿标签" })
        assertTrue(sync.operationsForEntity(SyncEntityType.NOTE, "n-rollback").isEmpty())
    }
}

// 03.4：持久化重启恢复 IN_FLIGHT、确认删除回写 serverSeq、合并批次与源锁、整页拉取与游标推进同事务。
internal suspend fun NoteRepositoryContract.syncPersistenceAndRecovery() {
    val spaceA = NoteSpace.Account("uid-a")
    val spaceB = NoteSpace.Account("uid-b")
    var clock = 5000L

    var originalOpId = ""
    openDatabase { db ->
        val guest = RoomNoteRepository(db, NoteSpace.Guest, now = { ++clock })
        guest.insert(Note("guest-src-1", "待迁入游客笔记1", 80), listOf("游客独有"))
        guest.insert(Note("guest-src-2", "待迁入游客笔记2", 90))
        guest.edit("guest-src-2", "冻结后被游客修改", 95)

        val repo = RoomNoteRepository(db, spaceA, now = { ++clock })
        val sync = RoomSyncRepository(db, spaceA, now = { ++clock })

        repo.insert(Note("n-recover", "待恢复笔记", 100))
        originalOpId = sync.operationsForEntity(SyncEntityType.NOTE, "n-recover").single().opId
        assertEquals(listOf(originalOpId), sync.listPendingOperations().map { it.opId })
        assertTrue(sync.markInFlight(originalOpId))
        assertTrue(sync.listPendingOperations().isEmpty())
        assertEquals(SyncOpStatus.IN_FLIGHT, sync.operationsForEntity(SyncEntityType.NOTE, "n-recover").single().status)

        // 标记失败计数观察。
        assertTrue(sync.markFailed(originalOpId))
        assertEquals(1, sync.observeFailedCount().first())
        assertTrue(sync.markInFlight(originalOpId))

        // 合并批次锁定游客源记录，防止其他账号重复迁入（guest-src-2 故意按旧修订号 1 冻结以模拟冻结后被改）。
        sync.createMergeBatch(
            batchId = "batch-1",
            items = listOf(
                MergeItemEntity("batch-1", "guest-src-1", "acct-dst-1", sourceLocalRev = 1L),
                MergeItemEntity("batch-1", "guest-src-2", "acct-dst-2", sourceLocalRev = 1L),
            ),
        )
        assertTrue(sync.isSourceLockedByMerge("guest-src-1"))
        val syncB = RoomSyncRepository(db, spaceB, now = { ++clock })
        assertFailsWith<IllegalStateException> {
            syncB.createMergeBatch(
                batchId = "batch-b",
                items = listOf(MergeItemEntity("batch-b", "guest-src-1", "acct-b-1", sourceLocalRev = 1L)),
            )
        }
    }

    // 模拟进程重启重开数据库：IN_FLIGHT 恢复为 PENDING 且沿用原 opId，合并批次和游标保持持久化。
    openDatabase { db ->
        val guest = RoomNoteRepository(db, NoteSpace.Guest, now = { ++clock })
        val sync = RoomSyncRepository(db, spaceA, now = { ++clock })
        assertEquals(1, sync.recoverInterruptedOperations())
        val recovered = sync.operationsForEntity(SyncEntityType.NOTE, "n-recover").single()
        assertEquals(originalOpId, recovered.opId)
        assertEquals(SyncOpStatus.PENDING, recovered.status)
        assertEquals(2, recovered.attempts)

        // 确认批次项与完成批次后释放源锁定，且在同事务按冻结修订号清理或保留游客源笔记。
        assertEquals(listOf("batch-1"), sync.activeMergeBatches().map { it.batchId })
        // 旧批次 ID 流入其他账号时，不得读明细、确认源记录或完成批次。
        val syncB = RoomSyncRepository(db, spaceB)
        assertTrue(syncB.mergeItems("batch-1").isEmpty())
        assertEquals(MergeConfirmResult.Missing, syncB.confirmMergeItem("batch-1", "guest-src-1"))
        assertFalse(sync.mergeItems("batch-1").first().confirmed)
        assertFalse(sync.markMergeBatchCompleted("batch-1"))
        assertEquals("batch-1", sync.activeMergeBatches().single().batchId)

        assertEquals(MergeConfirmResult.Cleaned, sync.confirmMergeItem("batch-1", "guest-src-1"))
        assertFalse(db.noteDao().hasNote(GUEST_SPACE_ID, "guest-src-1"))
        assertTrue(guest.observeTags().first().isEmpty())
        assertFalse(sync.markMergeBatchCompleted("batch-1"))

        assertEquals(MergeConfirmResult.SourceChanged, sync.confirmMergeItem("batch-1", "guest-src-2"))
        assertTrue(db.noteDao().hasNote(GUEST_SPACE_ID, "guest-src-2"))
        assertFalse(syncB.markMergeBatchCompleted("batch-1"))
        assertTrue(sync.markMergeBatchCompleted("batch-1"))
        assertFalse(sync.isSourceLockedByMerge("guest-src-1"))
        assertFalse(sync.isSourceLockedByMerge("guest-src-2"))
        assertTrue(sync.activeMergeBatches().isEmpty())

        // 拉取整页中途异常时，笔记写入与游标推进一起回滚。
        val failingCursor = SyncCursorEntity(spaceA.spaceId, lastServerSeq = 10L, SyncEntityType.NOTE, "r-1", 6000L)
        assertFailsWith<IllegalStateException> {
            sync.applyPullPage(failingCursor) { noteDao, _, sid ->
                noteDao.insert(NoteEntity(sid, "r-1", "远端拉取失败应回滚", 500, 500, localRev = 1L))
                error("pull page interrupted")
            }
        }
        assertNull(sync.loadCursor())
        assertFalse(db.noteDao().hasNote(spaceA.spaceId, "r-1"))

        // 正常整页拉取：远端写入与游标在同一事务提交，且不额外产生待同步上传操作。
        val beforePullOps = sync.listOperations().size
        sync.applyPullPage(failingCursor) { noteDao, _, sid ->
            noteDao.insert(NoteEntity(sid, "r-1", "远端同步笔记", 500, 500, localRev = 1L))
        }
        assertEquals(10L, sync.loadCursor()?.lastServerSeq)
        assertTrue(db.noteDao().hasNote(spaceA.spaceId, "r-1"))
        assertEquals(beforePullOps, sync.listOperations().size)

        // 确认删除回执同步写入 tombstone serverSeq。
        val repo = RoomNoteRepository(db, spaceA, now = { ++clock })
        assertTrue(repo.delete("n-recover"))
        val deleteOp = sync.operationsForEntity(SyncEntityType.NOTE, "n-recover").single()
        assertTrue(sync.acknowledgeOperation(deleteOp.opId, serverSeq = 42L))
        assertEquals(42L, sync.findTombstone(SyncEntityType.NOTE, "n-recover")?.serverSeq)
        assertNotNull(sync.loadCursor())
    }
}

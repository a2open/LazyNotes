@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import com.lazynotes.shared.ViewState
import com.lazynotes.shared.platform.ohosCalendar
import com.lazynotes.shared.sync.PullPage
import com.lazynotes.shared.sync.PushReceipt
import com.lazynotes.shared.sync.PushRejectedException
import com.lazynotes.shared.sync.PushRejection
import com.lazynotes.shared.sync.RemoteChange
import com.lazynotes.shared.sync.RoomSyncRepository
import com.lazynotes.shared.sync.SyncEntityType
import com.lazynotes.shared.sync.SyncPayloadCodec
import com.lazynotes.shared.sync.SyncPhase
import com.lazynotes.shared.sync.SyncWorker
import com.lazynotes.shared.sync.guestMergeChanges
import com.lazynotes.shared.sync.guestMergeInvalidInput
import com.lazynotes.shared.sync.guestMergePromptLifecycle
import com.lazynotes.shared.sync.guestMergeRecovery
import com.lazynotes.shared.sync.guestMergeRollback
import com.lazynotes.shared.sync.pullClockSkew
import com.lazynotes.shared.sync.pullConflicts
import com.lazynotes.shared.sync.pullPages
import com.lazynotes.shared.sync.pullScheduling
import com.lazynotes.shared.sync.pushIsolation
import com.lazynotes.shared.sync.pushOrdering
import com.lazynotes.shared.sync.pushRecovery
import com.lazynotes.shared.sync.rejectedTagDeletion
import com.lazynotes.shared.tags.MAX_NOTE_TAGS
import com.lazynotes.shared.tags.TagManagementState
import com.lazynotes.shared.tags.TagManagementStore
import com.lazynotes.shared.tags.observeTagManagement
import com.lazynotes.shared.timeline.TimelineStore
import kotlinx.cinterop.toKString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import platform.posix.getenv
import platform.posix.unlink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

/** 通过 hdc 在鸿蒙设备执行。每个场景重开独立的临时文件，不访问应用沙箱里的笔记。 */
class OhosNotesTest {
    private fun verify(scenario: suspend NoteRepositoryContract.() -> Unit) {
        val root = getenv("TMPDIR")?.toKString()?.takeIf { it.startsWith('/') } ?: "/data/local/tmp"
        val path = "$root/lazynotes-${Uuid.random()}.db"
        try {
            runBlocking { NoteRepositoryContract(path) { ohosNotesBuilder(path) }.scenario() }
        } finally {
            for (suffix in listOf("", "-wal", "-shm", "-journal", ".lck")) unlink(path + suffix)
        }
    }

    @Test
    fun s01Empty() = verify { empty() }

    @Test
    fun s02Offline() = verify { offline() }

    @Test
    fun s03Text() = verify { text() }

    @Test
    fun s05Duplicate() = verify { duplicate() }

    @Test
    fun s08Recovery() = verify { recovery() }

    @Test
    fun guestMergeA01Recovery() = verify { guestMergeRecovery() }

    @Test
    fun guestMergeChangesAfterPreview() = verify { guestMergeChanges() }

    @Test
    fun guestMergeInvalidInputRollback() = verify { guestMergeInvalidInput() }

    @Test
    fun guestMergeFailureRollback() = verify { guestMergeRollback() }

    @Test
    fun guestMergeControllerLifecycle() = verify { guestMergePromptLifecycle() }

    // A05：从账号 A 切到账号 B，正文、同名标签、搜索结果、统计与待同步任务完全隔离，且不自动迁入游客笔记。
    @Test
    fun accountSwitchIsolationA05() = verify {
        openDatabase { db ->
            val guest = RoomNoteRepository(db, NoteSpace.Guest)
            val spaceA = NoteSpace.Account("account-a")
            val spaceB = NoteSpace.Account("account-b")
            val accountA = RoomNoteRepository(db, spaceA)
            val accountB = RoomNoteRepository(db, spaceB)
            val syncA = RoomSyncRepository(db, spaceA)
            val syncB = RoomSyncRepository(db, spaceB)

            guest.insert(Note("g-1", "游客灵感", 100), listOf("工作"))
            accountA.insert(Note("a-1", "账号A机密方案", 200), listOf("工作", "规划"))
            accountA.insert(Note("a-2", "账号A未分类", 210))
            accountB.insert(Note("b-1", "账号B日程", 300), listOf("工作"))

            assertEquals(listOf("g-1"), guest.observeTimeline().first().map { it.id })
            assertEquals(listOf("a-1", "a-2"), accountA.observeTimeline().first().map { it.id })
            assertEquals(listOf("b-1"), accountB.observeTimeline().first().map { it.id })

            val tagA = accountA.observeTags().first().first { it.name == "工作" }
            val tagB = accountB.observeTags().first().single()
            assertEquals(SpaceCounts(2, 2), accountA.observeCounts().first())
            assertEquals(SpaceCounts(1, 1), accountB.observeCounts().first())

            // 账号 B 搜索关键词、账号 A 的标签 ID 或未分类，均不能命中账号 A 或游客的笔记。
            assertTrue(accountB.search(NoteQuery(keyword = "机密")).first().isEmpty())
            assertTrue(accountB.search(NoteQuery(keyword = "游客")).first().isEmpty())
            assertTrue(accountB.search(NoteQuery(tagIds = setOf(tagA.id))).first().isEmpty())
            assertTrue(accountB.search(NoteQuery(untagged = true)).first().isEmpty())
            assertEquals(
                listOf("b-1"),
                accountB.search(NoteQuery(keyword = "日程", tagIds = setOf(tagB.id))).first().map { it.id },
            )

            // 账号 A 与账号 B 的待同步任务互不可见，各自只包含自身空间的操作。
            val opsA = syncA.listPendingOperations()
            val opsB = syncB.listPendingOperations()
            assertTrue(opsA.isNotEmpty())
            assertTrue(opsB.isNotEmpty())
            assertTrue(opsA.all { it.spaceId == spaceA.spaceId })
            assertTrue(opsB.all { it.spaceId == spaceB.spaceId })
            assertTrue(opsA.map { it.opId }.intersect(opsB.map { it.opId }.toSet()).isEmpty())
        }
    }

    @Test
    fun syncPullPagesContract() = verify { pullPages() }

    @Test
    fun syncPushRecoveryContract() = verify { pushRecovery() }

    @Test
    fun syncPushOrderingA04Contract() = verify { pushOrdering() }

    @Test
    fun syncPushIsolationA02Contract() = verify { pushIsolation() }

    @Test
    fun syncRejectedTagDeletionA02Contract() = verify { rejectedTagDeletion() }

    @Test
    fun syncPullConflictsA04Contract() = verify { pullConflicts() }

    @Test
    fun syncPullSchedulingContract() = verify { pullScheduling() }

    @Test
    fun syncPullClockSkewA03A04Contract() = verify { pullClockSkew() }

    // 04.2 A02：被拒标签仅标记关联笔记 syncFailed，不影响无关笔记上传；修正标签并重传后标记消失。
    @Test
    fun timelineSyncFailedMarkerIsolationAndRecoveryA02() = verify {
        val space = NoteSpace.Account("a02-timeline")
        openDatabase { db ->
            val notes = RoomNoteRepository(db, space)
            val sync = RoomSyncRepository(db, space)
            notes.insert(Note("tagged", "关联被拒标签", 1_000L), listOf("问题标签"))
            notes.insert(Note("clean", "无关笔记", 2_000L))
            val rejectedOp = sync.listOperations().first { it.entityType == SyncEntityType.TAG }
            val tagId = rejectedOp.entityId

            coroutineScope {
                val timeline = TimelineStore(
                    parent = this,
                    repository = { notes },
                    calendarAt = ::ohosCalendar,
                    replaceDraft = {},
                )
                val rejectedPhase = CompletableDeferred<Unit>()
                val uploaded = mutableListOf<String>()
                val worker = SyncWorker(
                    repository = sync,
                    report = { if (it == SyncPhase.ContentRejected) rejectedPhase.complete(Unit) },
                ) { op ->
                    if (op.opId == rejectedOp.opId) {
                        throw PushRejectedException(PushRejection.CONTENT_REJECTED)
                    }
                    uploaded += op.entityId
                    PushReceipt(serverSeq = uploaded.size.toLong(), deleted = false)
                }
                val workerJob = launch { worker.run() }
                try {
                    withTimeout(10_000) {
                        rejectedPhase.await()
                        assertEquals(listOf("clean"), uploaded)
                        val failedState = timeline.state.first { state ->
                            state.rows.size == 2 && state.rows.any { it.syncFailed }
                        }
                        assertTrue(failedState.rows.first { it.id == "tagged" }.syncFailed)
                        assertFalse(failedState.rows.first { it.id == "clean" }.syncFailed)
                        // 只改名，验证队列变化会自动唤醒上传，无需手动重试。
                        assertEquals(TagResult.Saved, notes.renameTag(tagId, "正常标签"))
                        sync.observeHead().first { it == null }
                        assertEquals(listOf("clean", tagId, "tagged"), uploaded)
                        val recovered = timeline.state.first { state ->
                            state.rows.none { it.syncFailed } &&
                                state.rows.any { it.id == "tagged" && it.tags.singleOrNull()?.name == "正常标签" }
                        }
                        assertEquals(listOf("tagged", "clean"), recovered.rows.map { it.id })
                        assertTrue(recovered.rows.none { it.syncFailed })
                    }
                } finally {
                    workerJob.cancelAndJoin()
                    timeline.close()
                }
            }
        }
    }

    // 04.1：离线发带标签笔记，联网后推送至云端，另一端增量拉取并重复拉取确认同一笔记只出现一次。
    @Test
    fun basicSyncOfflinePushAndIncrementalPullDedup() = verify {
        val senderSpace = NoteSpace.Account("sync-sender")
        val receiverSpace = NoteSpace.Account("sync-receiver")
        val remoteChanges = mutableListOf<RemoteChange>()
        var seq = 0L

        openDatabase { db ->
            val senderNotes = RoomNoteRepository(db, senderSpace)
            val senderSync = RoomSyncRepository(db, senderSpace)
            val receiverNotes = RoomNoteRepository(db, receiverSpace)
            val receiverSync = RoomSyncRepository(db, receiverSpace)

            // 离线发送带标签笔记，此时只写本地并进入待发队列。
            senderNotes.insert(Note("note-1", "离线记录的跨端笔记", 1_000L), listOf("工作", "灵感"))
            assertEquals(3, senderSync.listPendingOperations().size)

            // 恢复联网：SyncWorker 推送队列至模拟云端，将推送记录转为云端变更流。
            val pushWorker = SyncWorker(senderSync) { op ->
                seq++
                val json = requireNotNull(op.payloadJson)
                when (op.entityType) {
                    SyncEntityType.TAG -> {
                        val payload = SyncPayloadCodec.decodeTag(json)
                        remoteChanges += RemoteChange(
                            serverSeq = seq,
                            entityType = "TAG",
                            entityId = op.entityId,
                            deleted = false,
                            name = payload.name,
                        )
                    }
                    SyncEntityType.NOTE -> {
                        val payload = SyncPayloadCodec.decodeNote(json)
                        remoteChanges += RemoteChange(
                            serverSeq = seq,
                            entityType = "NOTE",
                            entityId = op.entityId,
                            deleted = false,
                            body = payload.body,
                            createdAtMs = payload.createdAtMs,
                            updatedAtMs = payload.updatedAtMs,
                            tagIds = payload.tagIds,
                        )
                    }
                }
                PushReceipt(serverSeq = seq, deleted = false)
            }
            coroutineScope {
                val job = launch { pushWorker.run() }
                try {
                    withTimeout(10_000) {
                        senderSync.observeHead().first { it == null }
                    }
                } finally {
                    job.cancelAndJoin()
                }
            }
            assertEquals(3, remoteChanges.size)

            // 另一端增量拉取：拿到同一条笔记和两个标签；重复拉取同一页和空页不产生副本。
            // 返回值表示是否还有下一页。末页也必须提交数据并推进游标。
            val page = PullPage(remoteChanges)
            assertFalse(receiverSync.receivePage(null, page))
            val cursor = assertNotNull(receiverSync.loadCursor())
            assertEquals(3L, cursor.lastServerSeq)
            val pulled = receiverNotes.observeTimeline().first()
            assertEquals(1, pulled.size)
            assertEquals("note-1", pulled.single().id)
            assertEquals("离线记录的跨端笔记", pulled.single().body)
            assertEquals(listOf("工作", "灵感"), pulled.single().tags.map { it.name })

            // 重复拉取（手动同步）不重复插入，也不生成多余待上传操作。
            assertFalse(receiverSync.receivePage(null, page))
            assertFalse(receiverSync.receivePage(cursor, PullPage(emptyList())))
            assertEquals(cursor, receiverSync.loadCursor())
            assertEquals(1, receiverNotes.observeTimeline().first().size)
            assertTrue(receiverSync.listOperations().isEmpty())
        }
    }

    // 同名账号标签和回滚的写入不能增加游客计数，移除最后一个关联后应回到空态。
    @Test
    fun guestTagManagement() = verify {
        openDatabase { db ->
            val guest = RoomNoteRepository(db)
            val account = RoomNoteRepository(db, NoteSpace.Account("other"))
            account.insert(Note("other", "账号笔记", 1), listOf("工作"))
            guest.insert(Note("a", "第一条", 2), listOf("工作", "工作"))
            // 用已有标签和互不重复的新标签，在笔记和关联写入后触发数量上限。
            val tooManyTags = listOf("工作") + List(MAX_NOTE_TAGS) { "临时$it" }
            assertFailsWith<InvalidNoteInput> {
                guest.insert(Note("over-limit", "标签超限", 3), tooManyTags)
            }
        }
        // 独立连接核对三张表，避免标签列表过滤掉未关联的残留标签。
        raw {
            assertEquals(1L, scalar("SELECT COUNT(*) FROM notes WHERE space_id = '$GUEST_SPACE_ID'"))
            assertEquals(1L, scalar("SELECT COUNT(*) FROM tags WHERE space_id = '$GUEST_SPACE_ID'"))
            assertEquals(1L, scalar("SELECT COUNT(*) FROM note_tags WHERE space_id = '$GUEST_SPACE_ID'"))
        }
        open {
            val guest = this
            withTimeout(10_000) {
                val store = TagManagementStore(this) { guest }
                val updates = Channel<TagManagementState>(Channel.CONFLATED)
                try {
                    observeTagManagement(store) { if (!it.loading) updates.trySend(it) }
                    val tag = updates.receive().tags.single()
                    assertEquals("工作", tag.name)
                    assertEquals(1, tag.count)
                    guest.insert(Note("b", "第二条", 4), listOf("工作"))
                    assertEquals(tag.copy(count = 2), updates.receive().tags.single())
                    guest.delete("a")
                    assertEquals(tag, updates.receive().tags.single())
                    guest.delete("b")
                    assertEquals(ViewState.Empty, updates.receive().viewState)
                } finally {
                    store.close()
                }
            }
        }
    }
}

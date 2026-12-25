package com.lazynotes.shared.notes

import androidx.sqlite.execSQL
import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import kotlinx.coroutines.flow.first
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun AccountSession.login(uid: String) {
    val scope = start(uid, "$uid@example.test")
    onAccessChecked(scope, AccountAccess.Active, uid)
}

/** A01：拒绝不留写入。确认后单事务迁入账号并立即清空游客源；重开库由队列继续上传剩余操作。 */
internal suspend fun NoteRepositoryContract.guestMergeRecovery() {
    val session = AccountSession().apply { login("a") }
    val space = NoteSpace.Account("a")
    lateinit var preview: GuestMergePreview
    lateinit var pending: List<SyncOperationEntity>
    openDatabase { db ->
        val guest = RoomNoteRepository(db)
        val account = RoomNoteRepository(db, space)
        val sync = RoomSyncRepository(db, space)
        val merge = GuestMergeCoordinator(db, session)
        // 故意让源 ID 与目标空间已有笔记重叠。
        repeat(50) { account.insert(Note("n$it", "账号$it", 100), listOf("Work")) }
        sync.listOperations().forEach { assertTrue(sync.acknowledgeOperation(it.opId)) }
        repeat(20) { guest.insert(Note("n$it", "游客$it", 200), listOf("work", "生活")) }
        guest.edit("n0", "已编辑", 300)
        val declined = assertNotNull(merge.preview())
        assertEquals("a@example.test", declined.email)
        assertEquals(20, declined.count)
        session.signOut(declined.scope)
        assertEquals(50, account.observeTimeline().first().size)
        assertEquals(20, guest.observeTimeline().first().size)
        assertTrue(sync.listOperations().isEmpty())

        session.login("a")
        assertEquals(GuestMergeResult.SessionChanged, merge.confirm(declined))
        preview = assertNotNull(merge.preview())
        assertEquals(GuestMergeResult.Accepted, merge.confirm(preview))
        // 游客空间在确认事务内已清空，重复确认或切号均无剩余可迁入内容。
        assertTrue(db.noteDao().timeline(GUEST_SPACE_ID).isEmpty())
        assertTrue(guest.observeTags().first().isEmpty())
        assertNull(merge.preview())

        val migrated = account.observeTimeline().first().drop(50)
        assertEquals(20, migrated.size)
        assertEquals("已编辑", migrated.first().body)
        assertEquals(300L, migrated.first().updatedAtMs)
        assertEquals(listOf("Work", "生活"), migrated.first().tags.map { it.name })
        assertEquals(2, account.observeTags().first().size)
        val operations = sync.listPendingOperations()
        assertEquals(21, operations.size)
        assertEquals(SyncEntityType.TAG, operations.first().entityType)
        assertEquals(migrated.map { it.id }, operations.drop(1).map { it.entityId })
        operations.take(8).forEach { assertTrue(sync.acknowledgeOperation(it.opId)) }
        assertFalse(sync.acknowledgeOperation(operations[7].opId))
        pending = operations.drop(8)
    }
    openDatabase { db ->
        val merge = GuestMergeCoordinator(db, session)
        session.login("b")
        assertNull(merge.preview())
        assertEquals(GuestMergeResult.SessionChanged, merge.confirm(preview))
        val other = RoomSyncRepository(db, NoteSpace.Account("b"))
        assertFalse(other.acknowledgeOperation(pending.first().opId))
        session.login("a")
        val sync = RoomSyncRepository(db, space)
        assertEquals(pending, sync.listPendingOperations())
        pending.reversed().forEach { assertTrue(sync.acknowledgeOperation(it.opId)) }
        assertTrue(sync.listOperations().isEmpty())
        assertTrue(db.noteDao().timeline(GUEST_SPACE_ID).isEmpty())
        assertEquals(70, db.noteDao().timeline(space.spaceId).size)
        assertNull(merge.preview())
    }
}

/** 预览后游客数据发生改名、新增、编辑或删除时必须重新确认，不得直接迁入或删除游客源。 */
internal suspend fun NoteRepositoryContract.guestMergeChanges() = openDatabase { db ->
    val session = AccountSession().apply { login("a") }
    val merge = GuestMergeCoordinator(db, session)
    val guest = RoomNoteRepository(db)
    val sync = RoomSyncRepository(db, NoteSpace.Account("a"))
    guest.insert(Note("one", "游客", 1), listOf("Work"))
    val tag = guest.observeTags().first().single()
    val first = assertNotNull(merge.preview())
    // 仅改变大小写也会改变显示名，需重新确认（标签名变更不改 note local_rev 时校验通过，正文/数量变更必须触发复核）。
    assertEquals(TagResult.Saved, guest.renameTag(tag.id, "work"))
    assertEquals(GuestMergeResult.Accepted, merge.confirm(first))
    assertTrue(db.noteDao().timeline(GUEST_SPACE_ID).isEmpty())
    assertEquals(listOf("work"), RoomNoteRepository(db, NoteSpace.Account("a")).observeTags().first().map { it.name })
    sync.listOperations().forEach { assertTrue(sync.acknowledgeOperation(it.opId)) }

    // 新增、编辑、删除游客笔记均触发 ReviewRequired，且不会污染账号或删除游客数据。
    guest.insert(Note("two", "新笔记", 2))
    val second = assertNotNull(merge.preview())
    guest.insert(Note("three", "待删除", 3))
    assertEquals(GuestMergeResult.ReviewRequired, merge.confirm(second))
    assertTrue(sync.listOperations().isEmpty())

    val third = assertNotNull(merge.preview())
    guest.edit("two", "新版本", 4)
    assertEquals(GuestMergeResult.ReviewRequired, merge.confirm(third))
    assertTrue(sync.listOperations().isEmpty())

    val fourth = assertNotNull(merge.preview())
    assertTrue(guest.delete("three"))
    assertEquals(GuestMergeResult.ReviewRequired, merge.confirm(fourth))
    assertTrue(sync.listOperations().isEmpty())
    assertEquals(1, guest.observeTimeline().first().size)

    val current = assertNotNull(merge.preview())
    assertEquals(GuestMergeResult.Accepted, merge.confirm(current))
    assertTrue(db.noteDao().timeline(GUEST_SPACE_ID).isEmpty())
    assertEquals(2, RoomNoteRepository(db, NoteSpace.Account("a")).observeTimeline().first().size)
    assertEquals("新版本", RoomNoteRepository(db, NoteSpace.Account("a")).observeTimeline().first().last().body)
    assertNull(merge.preview())
}

/** 在第二条目标入队时中断，验证已写入的首条、待发操作及游客空间清理全部回滚。 */
internal suspend fun NoteRepositoryContract.guestMergeRollback() {
    open {
        insert(Note("one", "第一条", 1))
        insert(Note("two", "第二条", 2))
    }
    raw {
        execSQL(
            """CREATE TRIGGER fail_merge BEFORE INSERT ON sync_operations
               WHEN (SELECT COUNT(*) FROM sync_operations) = 1
               BEGIN SELECT RAISE(ABORT, 'injected merge failure'); END""",
        )
    }
    openDatabase { db ->
        val merge = GuestMergeCoordinator(db, AccountSession().apply { login("a") })
        val space = NoteSpace.Account("a")
        val sync = RoomSyncRepository(db, space)
        val preview = assertNotNull(merge.preview())
        assertFailsWith<Exception> { merge.confirm(preview) }
        assertTrue(db.noteDao().timeline(space.spaceId).isEmpty())
        assertTrue(sync.listOperations().isEmpty())
        assertEquals(listOf("one", "two"), db.noteDao().timeline(GUEST_SPACE_ID).map { it.id })
        assertEquals(2, assertNotNull(merge.preview()).count)
    }
}

/** 验证 GuestMergeController 的登录弹出、拒绝保留、变更复核、确认同步回调及退出清理。 */
internal suspend fun NoteRepositoryContract.guestMergePromptLifecycle() = openDatabase { db ->
    val guest = RoomNoteRepository(db)
    guest.insert(Note("g1", "游客笔记 1", 100))
    guest.insert(Note("g2", "游客笔记 2", 200))

    val session = AccountSession()
    val dispatcher = kotlinx.coroutines.Dispatchers.Default.limitedParallelism(1)
    var syncedCount = 0
    kotlinx.coroutines.coroutineScope {
        // GuestMergeController 在传入作用域内持续订阅 session.state，结束时显式取消避免 coroutineScope 永不返回。
        val controllerJob = kotlinx.coroutines.SupervisorJob(coroutineContext[kotlinx.coroutines.Job])
        val controllerScope = kotlinx.coroutines.CoroutineScope(coroutineContext + controllerJob)
        try {
            val controller = com.lazynotes.shared.account.GuestMergeController(
                scope = controllerScope,
                session = session,
                openMerge = { s -> GuestMergeCoordinator(db, s) },
                ioDispatcher = dispatcher,
                onMerged = { syncedCount++ },
            )
            suspend fun awaitDialog(predicate: (com.lazynotes.shared.account.GuestMergeDialogState?) -> Boolean): com.lazynotes.shared.account.GuestMergeDialogState? {
                repeat(100) {
                    val current = controller.dialog.value
                    if (predicate(current)) return current
                    kotlinx.coroutines.delay(10)
                }
                return controller.dialog.value
            }

            // 登录后自动弹出并可拒绝保留。
            val firstScope = session.start("a", "a@example.test")
            session.onAccessChecked(firstScope, AccountAccess.Active, "a")
            controller.checkAfterLogin(firstScope)
            val shown = assertNotNull(awaitDialog { it != null })
            assertEquals(2, shown.noteCount)
            assertEquals("a@example.test", shown.email)
            controller.dismiss()
            assertNull(controller.dialog.value)
            assertEquals(2, guest.observeTimeline().first().size)

            // 重新登录后游客新增一条笔记，确认应触发 ReviewRequired 并更新数量至 3。
            controller.checkAfterLogin(firstScope)
            assertNotNull(awaitDialog { it != null })
            guest.insert(Note("g3", "游客笔记 3", 300))
            controller.confirm()
            val reviewed = assertNotNull(awaitDialog { it?.reviewRequired == true })
            assertEquals(3, reviewed.noteCount)

            // 同代次临时切为 Pending（如后台续期遇断网）不得关闭弹窗；期间点确认应进入 failed 状态待恢复。
            session.onAccessChecked(firstScope, AccountAccess.Pending)
            val keptOnPending = assertNotNull(awaitDialog { it != null })
            assertEquals(3, keptOnPending.noteCount)
            controller.confirm()
            val pendingFailed = assertNotNull(awaitDialog { it?.failed == true })
            assertEquals(3, pendingFailed.noteCount)

            // 恢复 Active 后点击重试确认完成迁入并触发同步回调。
            session.onAccessChecked(firstScope, AccountAccess.Active, "a")
            controller.confirm()
            assertNull(awaitDialog { it == null })
            assertEquals(1, syncedCount)
            assertEquals(3, RoomNoteRepository(db, NoteSpace.Account("a")).observeTimeline().first().size)

            // 退出时自动清理未关闭弹窗。
            guest.insert(Note("g4", "退出测试", 400))
            controller.checkAfterLogin(firstScope)
            assertNotNull(awaitDialog { it != null })
            session.signOut(firstScope)
            assertNull(awaitDialog { it == null })
        } finally {
            controllerJob.cancel()
        }
    }
}

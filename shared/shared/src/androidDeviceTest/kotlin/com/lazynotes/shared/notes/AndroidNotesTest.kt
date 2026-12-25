package com.lazynotes.shared.notes

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

/** 每个仓储场景使用独立的 Android 临时库，结束后清理。 */
class AndroidNotesTest {
    private fun verify(scenario: suspend NoteRepositoryContract.() -> Unit) = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, UUID.randomUUID().toString())
        check(directory.mkdir())
        try {
            val path = File(directory, DATABASE_NAME).absolutePath
            withContext(Dispatchers.Default) {
                NoteRepositoryContract(path) { androidNotesBuilder(context, path) }.scenario()
            }
        } finally {
            check(directory.deleteRecursively())
        }
    }

    @Test fun s01Empty() = verify { empty() }
    @Test fun s02Offline() = verify { offline() }
    @Test fun s03Text() = verify { text() }
    @Test fun s04Order() = verify { order() }
    @Test fun s05Duplicate() = verify { duplicate() }
    @Test fun s06Missing() = verify { missing() }
    @Test fun s07Observe() = verify { observe() }
    @Test fun s08Recovery() = verify { recovery() }

    @Test fun db01Migration() = verify { migration() }
    @Test fun migrateV3TagIndex() = verify { migrateTagIndex() }

    // 历史 v1 库文件重建后验证表结构与重开持久化。
    @Test fun db01HistoricalFile() = verify {
        val input = checkNotNull(AndroidNotesTest::class.java.getResourceAsStream("/notes-v1-3cfc9ef.db"))
        input.use { source -> File(path).outputStream().use { source.copyTo(it) } }
        verifyLegacyReset()
    }

    @Test fun db02Attach() = verify { attach() }
    @Test fun db03Cleanup() = verify { cleanup() }
    @Test fun db04Manage() = verify { manage() }
    @Test fun db05Keyword() = verify { keyword() }
    @Test fun db06Intersection() = verify { intersection() }
    @Test fun db07Range() = verify { range() }
    @Test fun db08Rollback() = verify { rollback() }
    @Test fun db09ReadBodyOnce() = verify { readBodyOnce() }
    @Test fun st08Organization() = verify { organization() }
    @Test fun searchScale() = verify { measureSearch() }
    @Test fun v03SpaceIsolation() = verify { spaceIsolation() }
    @Test fun v03TransactionalSyncQueue() = verify { transactionalSyncQueue() }
    @Test fun v03GuestMergeRecovery() = verify { guestMergeRecovery() }
    @Test fun v03GuestMergeChanges() = verify { guestMergeChanges() }
    @Test fun v03GuestMergeRollback() = verify { guestMergeRollback() }
    @Test fun v03GuestMergePromptLifecycle() = verify { guestMergePromptLifecycle() }
    @Test fun v03PullPages() = verify { pullPages() }
    @Test fun v03PullTagBetweenPages() = verify { pullTagBetweenPages() }
    @Test fun v03PullSameNameRename() = verify { pullSameNameRename() }
    @Test fun v03PullSameNameDelete() = verify { pullSameNameDelete() }
    @Test fun v03PullRenameOrder() = verify { pullRenameOrder() }
    @Test fun v03PullTagManagement() = verify { pullTagManagement() }
    @Test fun v03PullConflicts() = verify { pullConflicts() }
    @Test fun v03PullClockSkew() = verify { pullClockSkew() }
    @Test fun v03PullScheduling() = verify { pullScheduling() }
    @Test fun v03PushSession() = verify { pushSession() }
    @Test fun v03PushSwitchInFlight() = verify { pushSwitchInFlight() }
    @Test fun v03PushAuthentication() = verify { pushAuthentication() }
    @Test fun v03PushRecovery() = verify { pushRecovery() }
    @Test fun v03PushOrdering() = verify { pushOrdering() }
    @Test fun v03SyncPersistenceAndRecovery() = verify { syncPersistenceAndRecovery() }
}

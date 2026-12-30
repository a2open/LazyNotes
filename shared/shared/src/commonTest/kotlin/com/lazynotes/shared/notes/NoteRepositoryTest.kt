package com.lazynotes.shared.notes

import com.lazynotes.shared.sync.guestMergeChanges
import com.lazynotes.shared.sync.guestMergeInvalidInput
import com.lazynotes.shared.sync.guestMergePromptLifecycle
import com.lazynotes.shared.sync.guestMergeRecovery
import com.lazynotes.shared.sync.guestMergeRollback
import com.lazynotes.shared.sync.pullClockSkew
import com.lazynotes.shared.sync.pullConflicts
import com.lazynotes.shared.sync.pullPages
import com.lazynotes.shared.sync.pullRenameOrder
import com.lazynotes.shared.sync.pullSameNameDelete
import com.lazynotes.shared.sync.pullSameNameRename
import com.lazynotes.shared.sync.pullScheduling
import com.lazynotes.shared.sync.pullTagBetweenPages
import com.lazynotes.shared.sync.pullTagManagement
import com.lazynotes.shared.sync.pushAuthentication
import com.lazynotes.shared.sync.pushIsolation
import com.lazynotes.shared.sync.pushOrdering
import com.lazynotes.shared.sync.pushRecovery
import com.lazynotes.shared.sync.pushSession
import com.lazynotes.shared.sync.pushSwitchInFlight
import com.lazynotes.shared.sync.rejectedTagDeletion
import com.lazynotes.shared.sync.syncPersistenceAndRecovery
import com.lazynotes.shared.sync.syncProfileRequests
import com.lazynotes.shared.sync.transactionalSyncQueue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test

/** Android 和 iOS 逐项执行同一组仓储契约，各平台负责临时库的创建与清理。 */
internal abstract class NoteRepositoryTest {
    protected abstract suspend fun withRepository(scenario: suspend NoteRepositoryContract.() -> Unit)

    private fun verify(scenario: suspend NoteRepositoryContract.() -> Unit) = runTest {
        withContext(Dispatchers.Default) { withRepository(scenario) }
    }

    protected open val uiDispatcher: CoroutineDispatcher get() = Dispatchers.Main.immediate

    @Test
    fun preserveDevelopmentV1() = verify { preserveDevelopmentV1() }

    @Test
    fun preserveDevelopmentV2() = verify { preserveDevelopmentV2() }

    @Test
    fun preserveDevelopmentV5() = verify { preserveDevelopmentV5() }

    @Test
    fun s01Empty() = verify { empty() }

    @Test
    fun s02Offline() = verify { offline() }

    @Test
    fun s03Text() = verify { text() }

    @Test
    fun s04Order() = verify { order() }

    @Test
    fun s05Duplicate() = verify { duplicate() }

    @Test
    fun s06Missing() = verify { missing() }

    @Test
    fun s07Observe() = verify { observe() }

    @Test
    fun s08Recovery() = verify { recovery() }

    @Test
    fun db02Attach() = verify { attach() }

    @Test
    fun db03Cleanup() = verify { cleanup() }

    @Test
    fun db04Manage() = verify { manage() }

    @Test
    fun db05Keyword() = verify { keyword() }

    @Test
    fun db06Intersection() = verify { intersection() }

    @Test
    fun db07Range() = verify { range() }

    @Test
    fun db08Rollback() = verify { rollback() }

    @Test
    fun db09ReadBodyOnce() = verify { readBodyOnce() }

    @Test
    fun st08Organization() = verify { organization(uiDispatcher) }

    @Test
    fun searchScale() = verify { measureSearch() }

    @Test
    fun v03SpaceIsolation() = verify { spaceIsolation() }

    @Test
    fun v03TransactionalSyncQueue() = verify { transactionalSyncQueue() }

    @Test
    fun v03GuestMergeRecovery() = verify { guestMergeRecovery() }

    @Test
    fun v03GuestMergeChanges() = verify { guestMergeChanges() }

    @Test
    fun v03GuestMergeRollback() = verify { guestMergeRollback() }

    @Test
    fun v03GuestMergeInvalidInput() = verify { guestMergeInvalidInput() }

    @Test
    fun v03InvalidInputDoesNotQueue() = verify { invalidInputDoesNotQueue() }

    @Test
    fun v03GuestMergePromptLifecycle() = verify { guestMergePromptLifecycle() }

    @Test
    fun v03SyncProfileRequests() = verify { syncProfileRequests() }

    @Test
    fun v03PullPages() = verify { pullPages() }

    @Test
    fun v03PullTagBetweenPages() = verify { pullTagBetweenPages() }

    @Test
    fun v03PullSameNameRename() = verify { pullSameNameRename() }

    @Test
    fun v03PullSameNameDelete() = verify { pullSameNameDelete() }

    @Test
    fun v03PullRenameOrder() = verify { pullRenameOrder() }

    @Test
    fun v03PullTagManagement() = verify { pullTagManagement() }

    @Test
    fun v03PullConflicts() = verify { pullConflicts() }

    @Test
    fun v03PullClockSkew() = verify { pullClockSkew() }

    @Test
    fun v03PullScheduling() = verify { pullScheduling() }

    @Test
    fun v03PushSession() = verify { pushSession() }

    @Test
    fun v03PushSwitchInFlight() = verify { pushSwitchInFlight() }

    @Test
    fun v03PushAuthentication() = verify { pushAuthentication() }

    @Test
    fun v03RejectedTagDeletion() = verify { rejectedTagDeletion() }

    @Test
    fun v03PushIsolation() = verify { pushIsolation() }

    @Test
    fun v03PushRecovery() = verify { pushRecovery() }

    @Test
    fun v03PushOrdering() = verify { pushOrdering() }

    @Test
    fun v03SyncPersistenceAndRecovery() = verify { syncPersistenceAndRecovery() }
}

package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.notes.ProfileStatsRepository
import com.lazynotes.shared.notes.SpaceCounts
import com.lazynotes.shared.sync.SyncPhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 验证鸿蒙订阅交付统计和身份快照，取消后恢复不会重放隐藏期间的中间值。 */
class OhosProfileTest {
    @Test
    fun retryResumeAndCloseGuestStats() {
        val parent = CoroutineScope(Dispatchers.Unconfined)
        val counts = MutableStateFlow(SpaceCounts())
        val repository = object : ProfileStatsRepository {
            override fun observeCounts() = counts
        }
        val retry = CompletableDeferred<ProfileStatsRepository>()
        var firstRead = true
        val store = ProfileStore(
            parent = parent,
            statsRepository = {
                if (firstRead) {
                    firstRead = false
                    error("模拟首次打开数据库失败")
                }
                retry.await()
            },
            session = null,
        )
        try {
            val received = mutableListOf<ProfileStats>()
            fun receive(state: ProfileState) {
                assertEquals(ProfileIdentity(), state.identity)
                received += state.stats
            }
            val first = observeProfile(store, ::receive)
            assertTrue(received.single().readFailed)
            // 暂停第二次读取，检查 ArkTS 订阅在计数返回前收到的状态。
            store.retryStats()
            assertEquals(ProfileStats(loading = true, readFailed = false), received.last())
            retry.complete(repository)
            assertEquals(ProfileStats(0, 0, loading = false), received.last())
            first.cancel()
            received.clear()
            counts.value = SpaceCounts(1, 1)
            counts.value = SpaceCounts(3, 2)
            assertTrue(received.isEmpty())
            observeProfile(store, ::receive)
            assertEquals(ProfileStats(3, 2, loading = false), received.single())

            // 未显式取消第二个句柄，关闭会话也应结束数据库与页面两层观察。
            store.close()
            assertEquals(0, counts.subscriptionCount.value)
            observeProfile(store, ::receive)
            assertEquals(1, received.size)
        } finally {
            parent.cancel()
        }
    }

    @Test
    fun signedInSyncStatusAndManualSync() {
        val parent = CoroutineScope(Dispatchers.Unconfined)
        val session = AccountSession()
        val scope = session.start("u1", "u1@example.com")
        session.onAccessChecked(scope, AccountAccess.Active, "u1", "u1@example.com")
        var syncRequests = 0
        val store = ProfileStore(
            parent = parent,
            statsRepository = {
                object : ProfileStatsRepository {
                    override fun observeCounts() = MutableStateFlow(SpaceCounts(2, 1))
                }
            },
            session = session,
            onRequestSync = { syncRequests++ },
        )
        try {
            val states = mutableListOf<ProfileState>()
            val sub = observeProfile(store) { states += it }
            assertEquals(ProfileSyncStatus.Idle, states.last().syncStatus)
            store.requestManualSync()
            assertEquals(1, syncRequests)

            // 同步中再次点击手动同步应被忽略。
            session.sync.value = scope to SyncPhase.Running
            assertEquals(ProfileSyncStatus.Syncing, states.last().syncStatus)
            store.requestManualSync()
            assertEquals(1, syncRequests)

            // 失败后允许再次手动重试，会话失效时提示 SyncUnavailable。
            session.sync.value = scope to SyncPhase.Failed
            assertEquals(ProfileSyncStatus.Failed, states.last().syncStatus)
            store.requestManualSync()
            assertEquals(2, syncRequests)

            session.onAccessChecked(scope, AccountAccess.ReauthenticationRequired)
            assertEquals(ProfileSyncStatus.ReauthenticationRequired, states.last().syncStatus)
            store.requestManualSync()
            assertEquals(2, syncRequests)
            assertEquals(ProfileError.SyncUnavailable, states.last().error)

            sub.cancel()
            store.close()
        } finally {
            parent.cancel()
        }
    }
}

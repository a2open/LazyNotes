package com.lazynotes.shared.profile

import com.lazynotes.shared.account.AccountAccess
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.notes.ProfileStatsRepository
import com.lazynotes.shared.notes.SpaceCounts
import com.lazynotes.shared.sync.SyncPhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileStoreTest {
    // 同步进度与会话代次绑定，旧会话迟到的错误不能污染新账号。
    @Test
    fun syncProgressIsSessionScoped() = runTest {
        val session = AccountSession()
        val a = session.start("a")
        session.onAccessChecked(a, AccountAccess.Active, "a")
        var requests = 0
        val store = ProfileStore(
            backgroundScope,
            { FakeStatsRepository() },
            session,
            onRequestSync = { requests++ }
        )
        session.sync.value = a to SyncPhase.Failed
        runCurrent()
        assertEquals(ProfileSyncStatus.Failed, store.snapshot.syncStatus)
        session.sync.value = a to SyncPhase.ContentRejected
        runCurrent()
        assertEquals(ProfileSyncStatus.ContentRejected, store.snapshot.syncStatus)
        session.sync.value = a to SyncPhase.Conflict
        runCurrent()
        assertEquals(ProfileSyncStatus.Conflict, store.snapshot.syncStatus)
        session.sync.value = a to SyncPhase.Failed
        runCurrent()
        store.requestManualSync()
        session.sync.value = a to SyncPhase.Running
        runCurrent()
        assertEquals(ProfileSyncStatus.Syncing, store.snapshot.syncStatus)
        store.requestManualSync()
        assertEquals(1, requests)
        val b = session.start("b")
        session.onAccessChecked(b, AccountAccess.Active, "b")
        session.sync.value = a to SyncPhase.Failed
        runCurrent()
        assertEquals(ProfileSyncStatus.Idle, store.snapshot.syncStatus)
        store.close()
    }

    private class FakeStatsRepository : ProfileStatsRepository {
        val counts = MutableStateFlow(SpaceCounts(0, 0))
        var failNext = false

        override fun observeCounts(): Flow<SpaceCounts> = flow {
            if (failNext) {
                failNext = false
                error("stats read failed")
            }
            counts.collect { emit(it) }
        }
    }

    private class FakeProfileService : ProfileService {
        var saveNicknameGate: CompletableDeferred<String?>? = null
        var failNickname = false
        var avatarGate: CompletableDeferred<String>? = null
        var failAvatar = false
        val replacedHistory = mutableListOf<Pair<String, String?>>()

        override suspend fun saveNickname(userId: String, nickname: String?): String? {
            saveNicknameGate?.let { return it.await() }
            if (failNickname) error("network error")
            return ProfileInputRules.normalizeNickname(nickname)
        }

        override suspend fun replaceAvatar(
            userId: String,
            sourcePath: String,
            previousAvatarUrl: String?
        ): String {
            replacedHistory += sourcePath to previousAvatarUrl
            avatarGate?.let { return it.await() }
            if (failAvatar) error("upload error")
            return "cloud://avatars/$userId/$sourcePath"
        }
    }

    // 02.4：游客和跳过昵称的账号共用默认称呼，退出时清除自定义标题与编辑权限。
    @Test
    fun loginAndSignOutUpdateProfileIdentity() = runTest {
        val session = AccountSession()
        val store =
            ProfileStore(backgroundScope, { FakeStatsRepository() }, session, FakeProfileService())
        runCurrent()
        assertFalse(store.snapshot.identity.signedIn)
        assertEquals("懒人笔记", store.snapshot.identity.timelineTitle)
        assertEquals("懒人", store.snapshot.identity.displayName)
        assertEquals("游客 · 仅在本机记录", store.snapshot.identity.subtitle)

        val scope = session.start("u-1", email = "demo@example.com")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        runCurrent()
        assertTrue(store.snapshot.identity.signedIn)
        assertEquals("demo@example.com", store.snapshot.identity.subtitle)
        assertEquals("懒人笔记", store.snapshot.identity.timelineTitle)
        assertEquals("懒人", store.snapshot.identity.displayName)
        assertEquals("未设置", store.snapshot.identity.nicknameSummary)

        session.publishNickname(scope, "小满")
        runCurrent()
        assertEquals("小满", store.snapshot.identity.timelineTitle)
        session.signOut(scope)
        runCurrent()
        assertFalse(store.snapshot.identity.signedIn)
        assertEquals("懒人笔记", store.snapshot.identity.timelineTitle)
        assertEquals("懒人", store.snapshot.identity.displayName)
        assertFalse(store.snapshot.canEditProfile)
        store.close()
    }

    // 主动填写「懒人」与清空昵称的展示结果不同，两处标题均须跟随保存结果。
    @Test
    fun savingNicknameUpdatesProfileAndSession() = runTest {
        val session = AccountSession()
        val scope = session.start("u-1")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        val store =
            ProfileStore(backgroundScope, { FakeStatsRepository() }, session, FakeProfileService())
        runCurrent()

        fun saveAndCheck(input: String, saved: String?, title: String) {
            store.openNicknameEditor()
            store.updateNicknameDraft(input)
            store.saveNickname()
            runCurrent()
            val identity = store.snapshot.identity
            assertEquals(saved, identity.customNickname)
            assertEquals(title, identity.timelineTitle)
            assertEquals(saved ?: "懒人", identity.displayName)
            assertEquals(saved ?: "未设置", identity.nicknameSummary)
            assertEquals(title, session.state.value?.timelineTitle)
            assertNull(store.snapshot.nicknameDraft)
        }

        saveAndCheck("  小满  ", "小满", "小满")
        saveAndCheck("懒人", "懒人", "懒人")
        saveAndCheck("   ", null, "懒人笔记")
        store.close()
    }

    // 02.4：昵称超限和保存失败均保留编辑弹层和草稿，不修改已保存昵称。
    @Test
    fun nicknameValidationAndSaveFailureKeepDraft() = runTest {
        val session = AccountSession()
        val scope = session.start("u-1", email = "a@example.com")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        session.publishNickname(scope, "旧名")
        val service = FakeProfileService()
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = { FakeStatsRepository() },
            session = session,
            service = service,
        )
        runCurrent()

        store.openNicknameEditor()
        store.updateNicknameDraft("字".repeat(NICKNAME_LIMIT + 1))
        assertEquals(ProfileError.NicknameTooLong, store.snapshot.error)
        assertFalse(store.snapshot.canSaveNickname)
        store.saveNickname()
        runCurrent()
        assertEquals("旧名", store.snapshot.identity.customNickname)

        service.failNickname = true
        store.updateNicknameDraft("新名")
        assertTrue(store.snapshot.canSaveNickname)
        store.saveNickname()
        runCurrent()
        assertEquals(ProfileError.NicknameSaveFailed, store.snapshot.error)
        assertEquals("新名", store.snapshot.nicknameDraft)
        assertEquals("旧名", store.snapshot.identity.customNickname)
        store.close()
    }

    // 02.4：头像替换成功传入旧值用于清理；替换失败保留旧头像不变。
    @Test
    fun avatarReplacementKeepsOldValueOnFailure() = runTest {
        val session = AccountSession()
        val scope = session.start("u-1", email = "a@example.com")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        val service = FakeProfileService()
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = { FakeStatsRepository() },
            session = session,
            service = service,
        )
        runCurrent()

        store.replaceAvatar("first.jpg")
        runCurrent()
        assertEquals("cloud://avatars/u-1/first.jpg", store.snapshot.identity.avatarPath)
        assertEquals("cloud://avatars/u-1/first.jpg", session.state.value?.avatarUrl)
        assertEquals(listOf<Pair<String, String?>>("first.jpg" to null), service.replacedHistory)

        service.failAvatar = true
        store.replaceAvatar("second.jpg")
        runCurrent()
        assertEquals(ProfileError.AvatarUploadFailed, store.snapshot.error)
        assertEquals("cloud://avatars/u-1/first.jpg", store.snapshot.identity.avatarPath)
        assertEquals("cloud://avatars/u-1/first.jpg", session.state.value?.avatarUrl)
        assertEquals(
            Pair<String, String?>("second.jpg", "cloud://avatars/u-1/first.jpg"),
            service.replacedHistory.last()
        )
        store.close()
    }

    // 上传期间会话收到更新，失败只结束上传，不能恢复请求开始时的旧头像。
    @Test
    fun failedUploadKeepsLatestAccountAvatar() = runTest {
        val session = AccountSession()
        val scope = session.start("u-1")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        session.publishAvatar(scope, "old.jpg")
        val gate = CompletableDeferred<String>()
        val service = FakeProfileService().apply { avatarGate = gate }
        val store = ProfileStore(backgroundScope, { FakeStatsRepository() }, session, service)
        runCurrent()
        store.replaceAvatar("upload.jpg")
        runCurrent()
        session.publishAvatar(scope, "latest.jpg")
        runCurrent()
        gate.completeExceptionally(IllegalStateException("上传失败"))
        runCurrent()
        assertEquals("latest.jpg", store.snapshot.identity.avatarPath)
        assertEquals(ProfileError.AvatarUploadFailed, store.snapshot.error)
        assertFalse(store.snapshot.uploadingAvatar)
        store.close()
    }

    // 02.3 / 02.4：切换账号期间旧会话迟到的资料保存结果不得覆盖新账号。
    @Test
    fun staleProfileWriteIgnoredAfterAccountSwitch() = runTest {
        val session = AccountSession()
        val scopeA = session.start("u-a", email = "a@example.com")
        session.onAccessChecked(scopeA, AccountAccess.Active, "u-a")
        val gate = CompletableDeferred<String?>()
        val service = FakeProfileService().apply { saveNicknameGate = gate }
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = { FakeStatsRepository() },
            session = session,
            service = service,
        )
        runCurrent()

        store.openNicknameEditor()
        store.updateNicknameDraft("账号A昵称")
        store.saveNickname()
        runCurrent()
        assertTrue(store.snapshot.savingNickname)

        // 切换到账号 B，旧保存请求稍后完成。
        val scopeB = session.start("u-b", email = "b@example.com")
        session.onAccessChecked(scopeB, AccountAccess.Active, "u-b")
        runCurrent()
        gate.complete("账号A昵称")
        runCurrent()

        assertNull(store.snapshot.identity.customNickname)
        assertEquals("b@example.com", store.snapshot.identity.subtitle)
        assertNull(session.state.value?.nickname)
        store.close()
    }

    // 输入草稿不重建顶卡数据，统计变化只替换统计快照。
    @Test
    fun editingAndStatsUpdatesKeepIndependentHeaderData() = runTest {
        val session = AccountSession()
        val scope = session.start("u-1")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        val repository = FakeStatsRepository()
        val store = ProfileStore(backgroundScope, { repository }, session)
        runCurrent()
        val initial = store.snapshot
        store.openNicknameEditor()
        store.updateNicknameDraft("小满")
        assertSame(initial.identity, store.snapshot.identity)
        assertSame(initial.stats, store.snapshot.stats)
        repository.counts.value = SpaceCounts(8, 2)
        runCurrent()
        assertSame(initial.identity, store.snapshot.identity)
        assertEquals("小满", store.snapshot.nicknameDraft)
        val stats = store.snapshot.stats
        assertEquals(8, stats.noteCount)
        store.saveNickname()
        runCurrent()
        assertSame(stats, store.snapshot.stats)
        assertEquals("小满", store.snapshot.identity.displayName)
        store.close()
    }

    // 统计订阅跟随当前空间变化，读取失败后支持手动重试，手动同步仅发出事件。
    @Test
    fun statsObservationRetryAndManualSyncEvent() = runTest {
        val stats = FakeStatsRepository().apply { failNext = true }
        val session = AccountSession()
        var syncRequests = 0
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = { stats },
            session = session,
            onRequestSync = { syncRequests++ },
        )
        runCurrent()

        assertTrue(store.snapshot.stats.readFailed)
        assertEquals(ProfileError.StatsReadFailed, store.snapshot.error)

        stats.counts.value = SpaceCounts(noteCount = 7, tagCount = 3)
        store.retryStats()
        assertTrue(store.snapshot.stats.loading)
        assertFalse(store.snapshot.stats.readFailed)
        assertNull(store.snapshot.error)
        runCurrent()
        assertFalse(store.snapshot.stats.loading)
        assertFalse(store.snapshot.stats.readFailed)
        assertEquals(7, store.snapshot.stats.noteCount)
        assertEquals(3, store.snapshot.stats.tagCount)

        // 游客态手动同步不触发事件；登录后触发。
        store.requestManualSync()
        assertEquals(0, syncRequests)

        val scope = session.start("u-1", email = "a@example.com")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        runCurrent()
        store.requestManualSync()
        assertEquals(1, syncRequests)
        store.close()
    }

    // 已有计数后断流，重试期间保留计数，连续点击只发起一次读取，再次失败可继续重试。
    @Test
    fun retryKeepsLastCountsAndAllowsAnotherRetryAfterFailure() = runTest {
        var reads = 0
        val retryGate = CompletableDeferred<Unit>()
        val repository = object : ProfileStatsRepository {
            override fun observeCounts(): Flow<SpaceCounts> = flow {
                reads++
                if (reads == 1) emit(SpaceCounts(4, 2))
                if (reads == 2) retryGate.await()
                if (reads <= 2) error("统计读取中断")
                emit(SpaceCounts(5, 3))
            }
        }
        val store = ProfileStore(backgroundScope, { repository }, session = null)
        runCurrent()
        val failed = ProfileStats(4, 2, loading = false, readFailed = true)
        assertEquals(failed, store.snapshot.stats)

        store.retryStats()
        assertEquals(ProfileStats(4, 2, loading = true), store.snapshot.stats)
        assertNull(store.snapshot.error)
        // 等重试已开始再点击，避免协程尚未调度就被取消，掩盖重复订阅。
        runCurrent()
        assertEquals(2, reads)
        store.retryStats()
        runCurrent()
        assertEquals(2, reads)

        retryGate.complete(Unit)
        runCurrent()
        assertEquals(failed, store.snapshot.stats)
        assertEquals(ProfileError.StatsReadFailed, store.snapshot.error)

        store.retryStats()
        runCurrent()
        assertEquals(ProfileStats(5, 3, loading = false), store.snapshot.stats)
        assertNull(store.snapshot.error)
        store.close()
    }

    // Pending 不可编辑资料但允许手动重连；失效会话禁止手动同步并在同代次降级时取消在途写入。
    @Test
    fun inactiveSessionBlocksEditingAndSyncAndCancelsInFlightWrite() = runTest {
        val session = AccountSession()
        val gate = CompletableDeferred<String?>()
        val service = FakeProfileService().apply { saveNicknameGate = gate }
        var syncRequests = 0
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = { FakeStatsRepository() },
            session = session,
            service = service,
            onRequestSync = { syncRequests++ },
        )
        runCurrent()

        // 冷启动 Pending 态：已展示身份但不可编辑，手动同步允许向上游发起重连核验。
        val scope = session.start("u-1", email = "a@example.com")
        runCurrent()
        assertTrue(store.snapshot.identity.signedIn)
        assertFalse(store.snapshot.canEditProfile)
        assertEquals(ProfileSyncStatus.Offline, store.snapshot.syncStatus)
        store.openNicknameEditor()
        assertNull(store.snapshot.nicknameDraft)
        store.requestManualSync()
        assertEquals(1, syncRequests)
        assertNull(store.snapshot.error)

        // 核验 Active 后可编辑；保存期间会话被降级为 ReauthenticationRequired 时取消任务并关闭弹层。
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        runCurrent()
        assertTrue(store.snapshot.canEditProfile)
        store.openNicknameEditor()
        store.updateNicknameDraft("小满")
        store.saveNickname()
        runCurrent()
        assertTrue(store.snapshot.savingNickname)

        // 昵称保存期间禁止并发替换头像。
        store.replaceAvatar("concurrent.jpg")
        assertFalse(store.snapshot.uploadingAvatar)

        session.onAccessChecked(scope, AccountAccess.ReauthenticationRequired)
        runCurrent()
        assertFalse(store.snapshot.canEditProfile)
        assertFalse(store.snapshot.savingNickname)
        assertNull(store.snapshot.nicknameDraft)
        assertEquals(ProfileSyncStatus.ReauthenticationRequired, store.snapshot.syncStatus)
        store.requestManualSync()
        assertEquals(1, syncRequests)
        assertEquals(ProfileError.SyncUnavailable, store.snapshot.error)

        gate.complete("小满")
        runCurrent()
        assertNull(store.snapshot.identity.customNickname)
        assertNull(session.state.value?.nickname)
        store.close()
    }

    // 昵称编辑不误清统计失败错误；头像上传失败时回收临时缩略图，清理异常不影响主流程。
    @Test
    fun nicknameEditorPreservesStatsErrorAndFailedAvatarCleansTempCache() = runTest {
        val session = AccountSession()
        val scope = session.start("u-1", email = "a@example.com")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        val stats = FakeStatsRepository().apply { failNext = true }
        val service = FakeProfileService().apply { failAvatar = true }
        val discarded = mutableListOf<String>()
        val io = StandardTestDispatcher(testScheduler)
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = { stats },
            session = session,
            service = service,
            discardCachedAvatar = { path ->
                discarded += path
                error("io error ignored")
            },
            ioDispatcher = io,
        )
        runCurrent()
        assertEquals(ProfileError.StatsReadFailed, store.snapshot.error)

        store.openNicknameEditor()
        assertEquals(ProfileError.StatsReadFailed, store.snapshot.error)
        store.updateNicknameDraft("小满")
        assertEquals(ProfileError.StatsReadFailed, store.snapshot.error)
        store.dismissNicknameEditor()
        assertEquals(ProfileError.StatsReadFailed, store.snapshot.error)

        store.replaceAvatar("/cache/avatars/temp.jpg")
        runCurrent()
        assertEquals(ProfileError.AvatarUploadFailed, store.snapshot.error)
        assertEquals(listOf("/cache/avatars/temp.jpg"), discarded)
        // 重试和恢复统计都不能清掉头像上传错误。
        store.retryStats()
        assertTrue(store.snapshot.stats.loading)
        assertEquals(ProfileError.AvatarUploadFailed, store.snapshot.error)
        runCurrent()
        assertEquals(ProfileStats(0, 0, loading = false), store.snapshot.stats)
        assertEquals(ProfileError.AvatarUploadFailed, store.snapshot.error)
        store.close()
    }

    // 用户上传中直接返回主页，页面协程被取消后仍须回收已移交的临时缩略图。
    @Test
    fun closeDuringAvatarUploadDiscardsOnlyPendingThumbnail() = runTest {
        val session = AccountSession()
        val owner = session.start("u-1", avatarUrl = "/cache/avatars/old.jpg")
        session.onAccessChecked(owner, AccountAccess.Active, "u-1")
        val service = FakeProfileService().apply { avatarGate = CompletableDeferred() }
        val discarded = mutableListOf<String>()
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = { error("个人信息页无需统计") },
            session = session,
            service = service,
            discardCachedAvatar = { discarded += it },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            subscribeStats = false,
        )
        runCurrent()
        store.replaceAvatar("/cache/avatars/new.jpg")
        runCurrent()
        assertTrue(store.snapshot.uploadingAvatar)
        assertEquals(1, service.replacedHistory.size)
        store.close()
        runCurrent()
        assertEquals(listOf("/cache/avatars/new.jpg"), discarded)
        assertEquals("/cache/avatars/old.jpg", session.state.value?.avatarUrl)
    }

    // 子页面（个人信息、设置、账号安全）关闭统计订阅后，不触发本地库统计查询。
    @Test
    fun disabledStatsSubscriptionSkipsRepositoryLookup() = runTest {
        val session = AccountSession()
        val scope = session.start("u-1", email = "demo@example.com")
        session.onAccessChecked(scope, AccountAccess.Active, "u-1")
        var repoLookups = 0
        val store = ProfileStore(
            parent = backgroundScope,
            statsRepository = {
                repoLookups++
                FakeStatsRepository()
            },
            session = session,
            subscribeStats = false,
        )
        runCurrent()
        store.retryStats()
        runCurrent()
        assertEquals(0, repoLookups)
        assertTrue(store.snapshot.identity.signedIn)
        assertEquals("demo@example.com", store.snapshot.identity.email)
        store.close()
    }
}

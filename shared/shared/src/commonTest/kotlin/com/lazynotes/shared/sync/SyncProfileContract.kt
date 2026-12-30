package com.lazynotes.shared.sync

import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.CloudBaseAuth
import com.lazynotes.shared.account.SessionVault
import com.lazynotes.shared.cloudbase.CloudBaseClient
import com.lazynotes.shared.notes.*
import com.lazynotes.shared.profile.CountingProfileService
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlin.test.*

/** 模拟上传暂不可用，逐次等到下一次上传，区分笔记重试、游客合并和个人主页手动同步。 */
internal suspend fun NoteRepositoryContract.syncProfileRequests() = openDatabase { db ->
    val space = NoteSpace.Account("a")
    val sync = RoomSyncRepository(db, space)
    RoomNoteRepository(db).insert(Note("guest", "待合并", 1))
    val uploads = Channel<Unit>(Channel.UNLIMITED)
    val client = failingUploadClient(uploads)
    val vault = object : SessionVault {
        override fun read(): String? = null
        override fun write(value: String) = Unit
        override fun clear() = Unit
    }
    // 账号事件和计数都在同一串行调度器执行，连续点击之间不让出执行权。
    withContext(Dispatchers.Default.limitedParallelism(1)) {
        val profiles = CountingProfileService()
        val store = AccountStore(
            this, CloudBaseAuth(client), vault, profileService = profiles,
            openMerge = { GuestMergeCoordinator(db, it) }, onClose = client::close,
        )
        try {
            withTimeout(15_000) {
                store.bindSync(client) { sync }
                assertNull(store.signInInteractive("a@example.test", "test"))
                store.session.sync.first { it?.second == SyncPhase.Idle }
                assertEquals(1, store.guestMergeDialog.first { it != null }?.noteCount)
                assertEquals(1, profiles.reads, "登录")
                RoomNoteRepository(db, space).insert(Note("new", "普通新增", 2))
                uploads.receive()
                sync.observeFailedCount().first { it == 1 }
                assertEquals(1, profiles.reads, "普通新增")
                repeat(10) {
                    store.requestNoteSync()
                    uploads.receive()
                }
                assertEquals(1, profiles.reads, "间隔重试")
                repeat(10) { store.requestNoteSync() }
                uploads.receive()
                assertEquals(1, profiles.reads, "密集重试")
                store.confirmGuestMerge()
                store.guestMergeDialog.first { it == null }
                uploads.receive()
                assertEquals(1, profiles.reads, "游客合并")
                assertEquals(2, sync.listOperations().size)
                assertEquals(0, db.noteDao().guestNoteCount())
                store.requestSync()
                uploads.receive()
                assertEquals(2, profiles.reads, "个人主页手动同步")
            }
        } finally {
            store.close()
        }
    }
}

private fun failingUploadClient(uploads: Channel<Unit>) = CloudBaseClient("test-env") {
    HttpClient(
        MockEngine { request ->
            when (request.url.encodedPath.substringAfterLast('/')) {
                "signin" -> respond("""{"sub":"a","access_token":"old","refresh_token":"refresh","expires_in":300}""")
                "checkAccountAccess" -> respond("""{"access":"ACTIVE","uid":"a"}""")
                "syncPull" -> respond("""{"access":"ACTIVE","uid":"a","changes":[],"tags":[],"hasMore":false}""")
                "syncPush" -> {
                    uploads.send(Unit)
                    respond("", HttpStatusCode.ServiceUnavailable)
                }

                else -> error("未预期的请求")
            }
        }
    )
}

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import com.lazynotes.shared.ViewState
import com.lazynotes.shared.tags.MAX_NOTE_TAGS
import com.lazynotes.shared.tags.TagManagementState
import com.lazynotes.shared.tags.TagManagementStore
import com.lazynotes.shared.tags.observeTagManagement
import kotlinx.cinterop.toKString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import platform.posix.getenv
import platform.posix.unlink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid

/** 通过 hdc 在鸿蒙设备执行。每个场景重开独立的临时文件，不访问应用沙箱里的笔记。 */
class OhosNotesTest {
    private fun verify(scenario: suspend NoteRepositoryContract.() -> Unit) {
        val root = getenv("TMPDIR")?.toKString()?.takeIf { it.startsWith('/') } ?: "/data/local/tmp"
        val path = "$root/lazynotes-${Uuid.random()}.db"
        try {
            runBlocking { NoteRepositoryContract(path) { ohosNotesBuilder(path) }.scenario() }
        } finally {
            for (suffix in listOf("", "-wal", "-shm", "-journal")) unlink(path + suffix)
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

package com.lazynotes.shared.sync

import com.lazynotes.shared.notes.*

import kotlin.test.*
import kotlinx.coroutines.flow.first

private val account = NoteSpace.Account("pull-tags")

/** 页间删除或解绑本地最后一条笔记，下一页仍可恢复相同标签。 */
internal suspend fun NoteRepositoryContract.pullTagBetweenPages() = openDatabase { db ->
    val repo = RoomSyncRepository(db, account)
    val notes = RoomNoteRepository(db, account)
    val tag = tagRow(1, "t", "工作")
    repo.receivePage(null, PullPage(listOf(tag, noteRow(2, "one", "t")), hasMore = true))
    assertTrue(notes.delete("one"))
    assertEquals(SyncEntityType.NOTE, repo.listOperations().single().entityType)
    assertTrue(notes.observeTags().first().isEmpty())
    repo.receivePage(repo.loadCursor(), PullPage(listOf(noteRow(3, "two", "t")), listOf(tag)))
    assertEquals(listOf(Tag("t", "工作")), notes.noteTags("two"))
    assertEquals(TagResult.Saved, notes.replaceTags("two", emptyList()))
    assertFalse(repo.isTombstoned("TAG", "t"))
    assertTrue(repo.operationsForEntity("TAG", "t").isEmpty())
    assertEquals(SpaceCounts(1, 0), notes.observeCounts().first())
}

// 两台设备独立创建同名标签。管理页、统计、检索看到一组，存储仍能区分真实来源。
private suspend fun NoteRepositoryContract.seedSameName() = openDatabase { db ->
    val repo = RoomSyncRepository(db, account)
    val notes = RoomNoteRepository(db, account)
    repo.receivePage(null, PullPage(listOf(tagRow(1, "a", "Work"), noteRow(2, "one", "a"))))
    repo.receivePage(
        repo.loadCursor(),
        PullPage(listOf(tagRow(3, "b", "work"), noteRow(4, "two", "b")))
    )
    assertEquals(listOf(TagCount("a", "Work", 2)), notes.observeTags().first())
    assertEquals(SpaceCounts(2, 1), notes.observeCounts().first())
    val result = notes.search(NoteQuery(tagIds = setOf("a"))).first()
    assertEquals(setOf("one", "two"), result.map { it.id }.toSet())
    assertTrue(result.all { it.tags == listOf(Tag("a", "Work")) })
}

/** 重开库后 B 单独改名，只影响绑定 B 的笔记。 */
internal suspend fun NoteRepositoryContract.pullSameNameRename() {
    seedSameName()
    openDatabase { db ->
        val repo = RoomSyncRepository(db, account)
        val notes = RoomNoteRepository(db, account)
        repo.receivePage(repo.loadCursor(), PullPage(listOf(tagRow(5, "b", "Study"))))
        assertEquals(listOf(Tag("a", "Work")), notes.noteTags("one"))
        assertEquals(listOf(Tag("b", "Study")), notes.noteTags("two"))
        assertTrue(repo.listOperations().isEmpty())
    }
}

/** 删除同名组中的 B，保留 A 及笔记正文，旧引用不能复活 B。 */
internal suspend fun NoteRepositoryContract.pullSameNameDelete() {
    seedSameName()
    openDatabase { db ->
        val repo = RoomSyncRepository(db, account)
        val notes = RoomNoteRepository(db, account)
        repo.receivePage(repo.loadCursor(), PullPage(listOf(RemoteChange(5, "TAG", "b", true))))
        assertEquals(listOf(Tag("a", "Work")), notes.noteTags("one"))
        assertEquals(emptyList(), notes.noteTags("two"))
        repo.receivePage(repo.loadCursor(), PullPage(listOf(noteRow(6, "two", "b"))))
        assertEquals(emptyList(), notes.noteTags("two"))
        assertTrue(repo.listOperations().isEmpty())
    }
}

/** 云端只保留最终版本。A 先占用 B 的旧名，B 到下一页才释放名称。 */
internal suspend fun NoteRepositoryContract.pullRenameOrder() = openDatabase { db ->
    val repo = RoomSyncRepository(db, account)
    val notes = RoomNoteRepository(db, account)
    repo.receivePage(
        null,
        PullPage(
            listOf(
                tagRow(1, "a", "Work"),
                tagRow(2, "b", "Study"),
                noteRow(3, "one", "a"),
                noteRow(4, "two", "b"),
            )
        )
    )
    repo.receivePage(repo.loadCursor(), PullPage(listOf(tagRow(6, "a", "Study")), hasMore = true))
    repo.receivePage(repo.loadCursor(), PullPage(listOf(tagRow(7, "b", "Other"))))
    assertEquals(listOf(Tag("a", "Study")), notes.noteTags("one"))
    assertEquals(listOf(Tag("b", "Other")), notes.noteTags("two"))
    assertEquals(7L, repo.loadCursor()?.lastServerSeq)
    // 同一条笔记同时引用两个 ID 时，同名期间只展示一次，分开后仍按原顺序展示。
    repo.receivePage(
        repo.loadCursor(),
        PullPage(listOf(noteRow(8, "one", "b", "a"), tagRow(9, "b", "Study")))
    )
    assertEquals(listOf(Tag("a", "Study")), notes.noteTags("one"))
    assertEquals(listOf(TagCount("a", "Study", 2)), notes.observeTags().first())
    repo.receivePage(
        repo.loadCursor(),
        PullPage(listOf(tagRow(10, "a", "Work"), tagRow(11, "b", "Other")))
    )
    assertEquals(listOf(Tag("b", "Other"), Tag("a", "Work")), notes.noteTags("one"))
    assertTrue(repo.listOperations().isEmpty())
}

/** 编辑单条笔记保留原 ID，用户通过管理页改名和删除时按界面展示的整组处理。 */
internal suspend fun NoteRepositoryContract.pullTagManagement() {
    seedSameName()
    openDatabase { db ->
        val repo = RoomSyncRepository(db, account)
        val notes = RoomNoteRepository(db, account)
        assertTrue(notes.edit("two", "修改", 5))
        assertEquals(TagResult.Saved, notes.replaceTags("two", listOf(TagChoice.Existing("a"))))
        val edits = repo.operationsForEntity("NOTE", "two")
        assertEquals(2, edits.size)
        for (op in edits) assertEquals(
            listOf("b"),
            SyncPayloadCodec.decodeNote(op.payloadJson!!).tagIds
        )
        assertEquals(TagResult.Saved, notes.renameTag("a", "项目"))
        assertEquals(listOf(TagCount("a", "项目", 2)), notes.observeTags().first())
        assertEquals(TagResult.CountChanged(2), notes.deleteTag("a", 1))
        assertEquals(TagResult.Saved, notes.deleteTag("a", 2))
        assertTrue(notes.observeTimeline().first().all { it.tags.isEmpty() })
        for (id in listOf("a", "b")) assertEquals(
            "DELETE",
            repo.operationsForEntity("TAG", id).single().action
        )
    }
}

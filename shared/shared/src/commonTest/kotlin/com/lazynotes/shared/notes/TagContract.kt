package com.lazynotes.shared.notes

import androidx.sqlite.SQLiteException
import androidx.sqlite.execSQL
import com.lazynotes.shared.sync.RoomSyncRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val a = Note("a", "Bike %", 10)
private val b = Note("b", "BIKE _", 10)
private val c = Note("c", "其他", 11)

// 04.6a：直接调用仓储也必须校验实际写入值。失败后核对原文、关联、修订号和待发快照。
internal suspend fun NoteRepositoryContract.invalidInputDoesNotQueue() = openDatabase { db ->
    val space = NoteSpace.Account("a")
    val repo = RoomNoteRepository(db, space)
    val sync = RoomSyncRepository(db, space)
    val nine = (1..9).map { "T$it" }
    repo.insert(a, nine + "t1")
    val before = repo.observeTimeline().first()
    val tag = before.single().tags.first()
    val operations = sync.listOperations()
    assertEquals(10, operations.size)
    val original = db.noteDao().findNote(space.spaceId, a.id)
    for (body in listOf(" \uFEFF\n", "\u001F", "字".repeat(1001))) {
        assertFailsWith<IllegalArgumentException> { repo.insert(b.copy(body = body)) }
        assertFailsWith<IllegalArgumentException> { repo.edit(a.id, body, 99) }
    }
    val bad = "wo\uFEFFrk"
    assertFailsWith<IllegalArgumentException> { repo.renameTag(tag.id, bad) }
    assertFailsWith<IllegalArgumentException> { repo.insert(b, listOf(" work")) }
    for (names in listOf(listOf("合法", bad), nine + "十")) {
        assertFailsWith<IllegalArgumentException> { repo.insert(b, names) }
        assertFailsWith<IllegalArgumentException> {
            repo.replaceTags(
                a.id,
                names.map { TagChoice.New(it) }
            )
        }
    }
    assertEquals(before, repo.observeTimeline().first())
    assertEquals(original, db.noteDao().findNote(space.spaceId, a.id))
    assertEquals(operations, sync.listOperations())
    assertNull(db.noteDao().findTag(space.spaceId, "十"))
}

// DB02：名称与已有 ID 混选时保留第一次出现的位置。
internal suspend fun NoteRepositoryContract.attach() {
    open {
        insert(a, listOf("Work", "work", "灵感"))
        insert(b)
        val work = observeTags().first().single { it.name == "Work" }
        val choices = listOf(TagChoice.New(" WORK "), TagChoice.Existing(work.id))
        assertEquals(TagResult.Saved, replaceTags(b.id, choices))
        assertTrue(edit(a.id, "修改 #词", 42))
        assertEquals(2, observeTags().first().single { it.id == work.id }.count)
    }
    open {
        val rows = observeTimeline().first()
        assertEquals("修改 #词", rows.first().body)
        assertEquals(listOf("Work", "灵感"), rows.first().tags.map { it.name })
        assertEquals(rows.first().tags.first(), rows.last().tags.single())
    }
}

// DB03：旧面板既不能恢复已清理的标签，也不能恢复已删除的笔记。
internal suspend fun NoteRepositoryContract.cleanup() {
    open {
        insert(a, listOf("旧"))
        val old = TagChoice.Existing(observeTags().first().single().id)
        assertEquals(TagResult.Saved, replaceTags(a.id, emptyList()))
        assertEquals(listOf(a), observeTimeline().first())
        assertEquals(TagResult.MissingTag, replaceTags(a.id, listOf(TagChoice.New("新"), old)))
        insert(b, listOf("项目"))
        assertTrue(delete(b.id))
        assertEquals(TagResult.MissingNote, replaceTags(b.id, listOf(old)))
        assertTrue(observeTags().first().isEmpty())
    }
    raw {
        assertEquals(0L, scalar("SELECT COUNT(*) FROM tags"))
        assertEquals(0L, scalar("SELECT COUNT(*) FROM note_tags"))
    }
}

// DB04：订阅首次读完后再改名，确认单独更新 tags 也会通知时间线。
internal suspend fun NoteRepositoryContract.manage() = open {
    insert(a, listOf("工作", "灵感"))
    insert(b, listOf("工作"))
    insert(c, listOf("Work"))
    val work = observeTags().first().single { it.name == "工作" }
    assertEquals(TagResult.NameConflict, renameTag(work.id, "WORK"))
    coroutineScope {
        val ready = CompletableDeferred<Unit>()
        val change = async {
            observeTimeline().onEach { ready.complete(Unit) }.first { rows ->
                rows.take(2).all { it.tags.first() == Tag(work.id, "项目") }
            }
        }
        ready.await()
        assertEquals(TagResult.Saved, renameTag(work.id, "项目"))
        assertEquals(3, change.await().size)
    }
    assertEquals(TagResult.Saved, deleteTag(work.id, 2))
    assertEquals(TagResult.MissingTag, deleteTag(work.id, 2))
    val rows = observeTimeline().first()
    assertEquals(a, rows[0].copy(tags = emptyList()))
    assertEquals("灵感", rows[0].tags.single().name)
    assertEquals(b, rows[1])
}

// DB05：按字面子串检索，不能把 SQL 通配符或标签名当成正文。
internal suspend fun NoteRepositoryContract.keyword() = open {
    insert(a)
    insert(b)
    insert(c, listOf("bike"))
    assertEquals(listOf(b, a), search(NoteQuery(" bike ")).first())
    assertEquals(listOf(a), search(NoteQuery("%")).first())
    assertEquals(listOf(b), search(NoteQuery("_")).first())
    edit(a.id, "新文", 99)
    delete(b.id)
    assertTrue(search(NoteQuery("Bike")).first().isEmpty())
}

// DB06：先筛笔记再取完整标签，多选必须全部命中。
internal suspend fun NoteRepositoryContract.intersection() = open {
    insert(a, listOf("工作", "灵感"))
    insert(b, listOf("工作"))
    insert(c)
    val first = observeTimeline().first().first()
    val both = NoteQuery("bike", tagIds = first.tags.map { it.id }.toSet())
    assertEquals(listOf(first), search(both).first())
    assertTrue(search(both.copy(fromMs = 11)).first().isEmpty())
    val single = both.copy(tagIds = setOf(first.tags.first().id))
    assertEquals(first, search(single).first().last())
    assertEquals(listOf(c), search(NoteQuery(untagged = true)).first())
}

// DB07：起点包含、终点排除，更新不改变创建时间范围。
internal suspend fun NoteRepositoryContract.range() = open {
    for (time in 9L..12L) insert(Note(time.toString(), "记录", time))
    edit("10", "修改", 15)
    assertEquals(
        listOf("11", "10"),
        search(NoteQuery(fromMs = 10, untilMs = 12)).first().map { it.id }
    )
}

// DB08：关系写入失败时回滚整条笔记和新标签，计数改变后必须再次确认。
internal suspend fun NoteRepositoryContract.rollback() {
    open { insert(a, listOf("工作")) }
    raw {
        execSQL(
            """CREATE TRIGGER reject_second BEFORE INSERT ON note_tags WHEN NEW.position = 1
            BEGIN SELECT RAISE(ABORT, '第二个标签写入失败'); END"""
        )
    }
    open {
        assertFailsWith<SQLiteException> { insert(b, listOf("其他", "工作")) }
        assertFailsWith<SQLiteException> {
            replaceTags(a.id, listOf(TagChoice.New("其他"), TagChoice.New("工作")))
        }
    }
    raw { assertEquals(1L, scalar("SELECT COUNT(*) FROM tags")) }
    open(FailOnce("SELECT", "note_tags")) {
        assertFailsWith<InjectedFailure> { search(NoteQuery()).first() }
        val original = search(NoteQuery()).first().single().tags.single()
        assertEquals("工作", original.name)
        val id = original.id
        insert(b, listOf("工作"))
        assertEquals(TagResult.CountChanged(2), deleteTag(id, 1))
        assertEquals(2, observeTags().first().single().count)
    }
}

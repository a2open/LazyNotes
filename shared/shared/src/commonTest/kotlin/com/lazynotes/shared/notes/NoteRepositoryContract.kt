package com.lazynotes.shared.notes

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class NoteRepositoryContract(private val builder: () -> RoomDatabase.Builder<NotesDatabase>) {
    private val a = Note("ffffffff-ffff-4fff-8fff-ffffffffffff", "第一条", 1000)
    private val b = Note("00000000-0000-4000-8000-000000000001", "第二条", 2000)

    // 每次创建新实例，但同一用例始终使用同一文件，避免把内存缓存误当作持久化。
    private suspend fun open(
        driver: SQLiteDriver = BundledSQLiteDriver(),
        block: suspend NoteRepository.() -> Unit,
    ) {
        val database = openNotesDatabase(builder(), driver)
        try {
            RoomNoteRepository(database.noteDao()).block()
        } finally {
            database.close()
        }
    }

    private suspend fun NoteRepository.expectRows(vararg notes: Note) {
        assertEquals(notes.toList(), observeTimeline().first())
    }

    suspend fun empty() = open { expectRows() }

    suspend fun offline() {
        val edited = a.copy(body = "改正", updatedAtMs = 3000)
        open {
            insert(a)
            insert(b)
            assertTrue(edit(a.id, edited.body, edited.updatedAtMs))
        }
        open {
            expectRows(edited, b)
            assertTrue(delete(b.id))
        }
        open { expectRows(edited) }
    }

    suspend fun text() {
        val original = a.copy(body = "  第一行\n\t#词  ")
        open {
            insert(original)
            for (blank in listOf("", " ", "\t", "\n", " \t\n")) {
                assertFailsWith<IllegalArgumentException> { insert(b.copy(body = blank)) }
                assertFailsWith<IllegalArgumentException> { edit(a.id, blank, 3000) }
            }
        }
        open { expectRows(original) }
    }

    suspend fun order() {
        val sameTime = Note(b.id, b.body, a.createdAtMs)
        val earlier = Note("00000000-0000-4000-8000-000000000002", "更早", 900)
        open {
            insert(a)
            insert(sameTime)
            insert(earlier)
            expectRows(earlier, a, sameTime)
            assertTrue(edit(a.id, "更新", 5000))
        }
        open { expectRows(earlier, a.copy(body = "更新", updatedAtMs = 5000), sameTime) }
    }

    suspend fun duplicate() {
        val sameBody = b.copy(body = a.body)
        open {
            insert(a)
            insert(sameBody)
            val failure = assertFailsWith<Exception> { insert(a.copy(body = "覆盖")) }
            if (failure is CancellationException) throw failure
            expectRows(a, sameBody)
        }
        open { expectRows(a, sameBody) }
    }

    suspend fun missing() {
        open {
            insert(a)
            assertTrue(delete(a.id))
            assertFalse(delete(a.id))
            assertFalse(edit(a.id, "迟到", 4000))
        }
        open { expectRows() }
    }

    suspend fun observe() = open {
        coroutineScope {
            fun subscribe(): Pair<Channel<List<Note>>, kotlinx.coroutines.Job> {
                val events = Channel<List<Note>>(Channel.CONFLATED)
                val job = launch { observeTimeline().collect { events.send(it) } }
                return events to job
            }

            suspend fun Channel<List<Note>>.awaitRows(vararg notes: Note) {
                val expected = notes.toList()
                while (receive() != expected) {
                    // Room 可能重复通知，外层测试超时限制等待时间。
                }
            }

            val (events, collector) = subscribe()
            events.awaitRows()
            insert(a)
            events.awaitRows(a)
            assertTrue(edit(a.id, "修改", 3000))
            events.awaitRows(a.copy(body = "修改", updatedAtMs = 3000))
            assertTrue(delete(a.id))
            events.awaitRows()
            val (otherEvents, otherCollector) = subscribe()
            otherEvents.awaitRows()
            collector.cancelAndJoin()
            insert(b)
            otherEvents.awaitRows(b)
            otherCollector.cancelAndJoin()
            expectRows(b)
        }
    }

    suspend fun recovery() {
        open { insert(a) }
        open(FailOnce("SELECT")) {
            assertFailsWith<InjectedFailure> { observeTimeline().first() }
            expectRows(a)
        }
        open(FailOnce("INSERT")) {
            assertFailsWith<InjectedFailure> { insert(b) }
        }
        open {
            expectRows(a)
            insert(b)
        }
        open { expectRows(a, b) }
    }
}

private class InjectedFailure : IllegalStateException()

// 只拦截目标业务语句，建表和 Room 自身的元数据查询走真实驱动。
private class FailOnce(
    private val operation: String,
    private val driver: SQLiteDriver = BundledSQLiteDriver(),
) : SQLiteDriver by driver {
    private val armed = MutableStateFlow(true)

    override fun open(fileName: String): SQLiteConnection {
        val connection = driver.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement {
                if (sql.trimStart().startsWith(operation, ignoreCase = true) &&
                    Regex("\\bnotes\\b", RegexOption.IGNORE_CASE).containsMatchIn(sql) &&
                    armed.compareAndSet(true, false)
                ) {
                    throw InjectedFailure()
                }
                return connection.prepare(sql)
            }
        }
    }
}

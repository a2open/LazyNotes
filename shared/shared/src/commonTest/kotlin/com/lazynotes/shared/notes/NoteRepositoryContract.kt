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

/** 双端共享同一组临时文件场景，覆盖 S01–S08 与 DB02–DB09。 */
internal class NoteRepositoryContract(
    val path: String,
    private val builder: () -> RoomDatabase.Builder<NotesDatabase>,
) {
    // 故意让 a 的 UUID 字典序大于 b，验证排序依赖 createdAtMs/local_seq 而非 UUID。
    private val a = Note("ffffffff-ffff-4fff-8fff-ffffffffffff", "第一条", 1000)
    private val b = Note("00000000-0000-4000-8000-000000000001", "第二条", 2000)

    // 每次创建新实例，但同一用例始终使用同一文件，避免把内存缓存误当作持久化。
    suspend fun open(
        driver: SQLiteDriver = BundledSQLiteDriver(),
        space: NoteSpace = NoteSpace.Guest,
        block: suspend RoomNoteRepository.() -> Unit,
    ) = openDatabase(driver) { db ->
        RoomNoteRepository(db, space).block()
    }

    /** 直接打开底层数据库实例，供多空间隔离与同步持久化测试共用同一文件。 */
    suspend fun openDatabase(
        driver: SQLiteDriver = BundledSQLiteDriver(),
        block: suspend (NotesDatabase) -> Unit,
    ) {
        val database = openNotesDatabase(builder(), driver)
        try {
            block(database)
        } finally {
            database.close()
        }
    }

    private suspend fun NoteRepository.expectRows(vararg notes: Note) {
        assertEquals(notes.toList(), observeTimeline().first())
    }

    // 仅在独立临时库复现开发版 v2 回退到新基线，明确记录破坏性重建及重开后的写入契约。
    suspend fun resetDevelopmentV2() {
        val db = BundledSQLiteDriver().open(path)
        try {
            for (sql in listOf(
                "CREATE TABLE notes(id TEXT, body TEXT, created_at_ms INTEGER, updated_at_ms INTEGER, local_seq INTEGER PRIMARY KEY)",
                "CREATE TABLE tags(id TEXT PRIMARY KEY, name TEXT, name_key TEXT)",
                "CREATE TABLE note_tags(note_id TEXT, tag_id TEXT, position INTEGER)",
                "INSERT INTO notes VALUES ('old', '旧笔记', 1, 1, 1)",
                "INSERT INTO tags VALUES ('t', '旧标签', '旧标签')",
                "INSERT INTO note_tags VALUES ('old', 't', 0)",
                "PRAGMA user_version = 2",
            )) {
                val statement = db.prepare(sql)
                try { statement.step() } finally { statement.close() }
            }
        } finally {
            db.close()
        }
        open {
            expectRows()
            insert(a)
        }
        open { expectRows(a) }
    }

    // 旧开发版 v5 与新 v1 表结构相同，仍须按版本重建。仅操作本测试的临时文件。
    suspend fun resetDevelopmentV5() {
        open { insert(a) }
        val driver = BundledSQLiteDriver()
        driver.open(path).use { db ->
            db.prepare("PRAGMA user_version = 5").use { it.step() }
        }
        open {
            expectRows()
            insert(b)
        }
        driver.open(path).use { db ->
            db.prepare("PRAGMA user_version").use {
                assertTrue(it.step())
                assertEquals(1L, it.getLong(0))
            }
        }
        open { expectRows(b) }
    }

    // S01：空库首次读取返回空列表。
    suspend fun empty() = open { expectRows() }

    // S02：离线写入、编辑、重开库验证持久化，再删除并重开确认。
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

    // S03：保留有效文本的首尾空白、换行与 #词，并拒绝纯空白新增和编辑。
    suspend fun text() {
        val original = a.copy(body = "  第一行\n\t#词  ")
        open {
            insert(original)
            // 新建不能混用读取模型中的标签 ID 和尚未解析为 ID 的名称。
            val tagged = b.copy(tags = listOf(Tag("id", "工作")))
            assertFailsWith<IllegalArgumentException> { insert(tagged) }
            assertFailsWith<IllegalArgumentException> { insert(tagged, listOf("工作")) }
            assertFailsWith<IllegalArgumentException> { insert(b, listOf("非法 名称")) }
            for (blank in listOf("", " ", "\t", "\n", " \t\n")) {
                assertFailsWith<IllegalArgumentException> { insert(b.copy(body = blank)) }
                assertFailsWith<IllegalArgumentException> { edit(a.id, blank, 3000) }
            }
        }
        open { expectRows(original) }
    }

    // S04：同毫秒按本机写入顺序排列、补写更早记录按时间排序，且编辑不改变顺序。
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

    // S05：允许不同 ID 同正文；重复 ID 插入抛错且不覆盖原记录（协程取消需继续上抛）。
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

    // S06：删除后的重复删除与迟到编辑均返回 false，重开库仍为空。
    suspend fun missing() {
        open {
            insert(a)
            assertTrue(delete(a.id))
            assertFalse(delete(a.id))
            assertFalse(edit(a.id, "迟到", 4000))
        }
        open { expectRows() }
    }

    // S07：增删改会推送最新列表；取消单个订阅后其他订阅继续正常接收变更。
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

    // S08：单次查询/写入故障向上传播且不损坏已有数据，后续重试与重开仍正常。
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

/** 独立连接用于检查库关闭后的底层持久化状态。 */
internal fun NoteRepositoryContract.raw(block: SQLiteConnection.() -> Unit) {
    BundledSQLiteDriver().open(path).use { it.block() }
}

internal fun SQLiteConnection.scalar(sql: String): Long = prepare(sql).use {
    check(it.step())
    it.getLong(0)
}

internal class InjectedFailure : IllegalStateException()

// 只拦截目标业务语句，建表和 Room 自身的元数据查询走真实驱动。
internal class FailOnce(
    private val operation: String,
    private val table: String = "notes",
    private val driver: SQLiteDriver = BundledSQLiteDriver(),
) : SQLiteDriver by driver {
    private val armed = MutableStateFlow(true)

    override fun open(fileName: String): SQLiteConnection {
        val connection = driver.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement {
                if (sql.trimStart().startsWith(operation, ignoreCase = true) &&
                    Regex("\\b$table\\b", RegexOption.IGNORE_CASE).containsMatchIn(sql) &&
                    // 通过 CAS 确保每个 FailOnce 实例只触发一次故障，用于验证随后的重试恢复。
                    armed.compareAndSet(true, false)
                ) {
                    throw InjectedFailure()
                }
                return connection.prepare(sql)
            }
        }
    }
}

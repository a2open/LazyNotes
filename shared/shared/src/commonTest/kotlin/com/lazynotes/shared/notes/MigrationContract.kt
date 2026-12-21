package com.lazynotes.shared.notes

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 独立连接只用于构造历史文件和检查库关闭后的持久化结果。 */
internal fun NoteRepositoryContract.raw(block: SQLiteConnection.() -> Unit) {
    BundledSQLiteDriver().open(path).use { it.block() }
}

internal fun SQLiteConnection.scalar(sql: String): Long = prepare(sql).use {
    check(it.step())
    it.getLong(0)
}

// DB01：按已归档的 1.json 冻结结构，刻意让序号不连续，防止重建表时悄悄重新编号。
internal suspend fun NoteRepositoryContract.migration() {
    raw {
        execSQL("""CREATE TABLE notes (id TEXT NOT NULL, body TEXT NOT NULL,
            created_at_ms INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL,
            local_seq INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)""")
        execSQL("CREATE UNIQUE INDEX index_notes_id ON notes(id)")
        execSQL("CREATE INDEX index_notes_created_at_ms_local_seq ON notes(created_at_ms, local_seq)")
        execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        execSQL("INSERT INTO room_master_table VALUES(42,'33cb52f22052c82dde80956f4dbd37bd')")
        execSQL("INSERT INTO notes VALUES('a','旧文\n#词',10,20,3),('b','同毫秒',10,10,7)")
        execSQL("PRAGMA user_version = 1")
    }
    verifyV1Upgrade()
}

/** 手工建库与历史版本写出的文件必须满足同一套回滚、重试、重开断言。 */
internal suspend fun NoteRepositoryContract.verifyV1Upgrade() {
    val a = Note("a", "旧文\n#词", 10, 20)
    val b = Note("b", "同毫秒", 10)
    val c = Note("c", "新增", 10)
    fun checkOldFile() = raw {
        assertEquals(1L, scalar("PRAGMA user_version"))
        assertEquals(2L, scalar("SELECT COUNT(*) FROM notes"))
        assertEquals(0L, scalar("SELECT COUNT(*) FROM sqlite_master WHERE name = 'tags'"))
    }
    checkOldFile()
    // 在第二张表创建前中断，第一次建表也必须被回滚。
    assertFailsWith<InjectedFailure> {
        open(FailOnce("CREATE TABLE", "note_tags")) { observeTimeline().first() }
    }
    checkOldFile()
    open {
        assertEquals(listOf(a, b), observeTimeline().first())
        insert(c)
    }
    open { assertEquals(listOf(a, b, c), observeTimeline().first()) }
    raw {
        assertEquals(2L, scalar("PRAGMA user_version"))
        assertEquals(3L, scalar("SELECT local_seq FROM notes WHERE id='a'"))
        assertEquals(7L, scalar("SELECT local_seq FROM notes WHERE id='b'"))
        assertEquals(8L, scalar("SELECT local_seq FROM notes WHERE id='c'"))
    }
}

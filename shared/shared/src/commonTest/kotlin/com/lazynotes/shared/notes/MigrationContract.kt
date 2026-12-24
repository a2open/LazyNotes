package com.lazynotes.shared.notes

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlin.test.assertEquals

/** 独立连接只用于构造旧库文件和检查库关闭后的持久化结果。 */
internal fun NoteRepositoryContract.raw(block: SQLiteConnection.() -> Unit) {
    BundledSQLiteDriver().open(path).use { it.block() }
}

internal fun SQLiteConnection.scalar(sql: String): Long = prepare(sql).use {
    check(it.step())
    it.getLong(0)
}

// 03.1（方案 B）：开发期未上架，遇到旧版 v1 文件时直接破坏性重建为干净的 v3 单库多空间表结构。
internal suspend fun NoteRepositoryContract.migration() {
    raw {
        execSQL(
            """CREATE TABLE notes (id TEXT NOT NULL, body TEXT NOT NULL,
            created_at_ms INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL,
            local_seq INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)""",
        )
        execSQL("CREATE UNIQUE INDEX index_notes_id ON notes(id)")
        execSQL("CREATE INDEX index_notes_created_at_ms_local_seq ON notes(created_at_ms, local_seq)")
        execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        execSQL("INSERT INTO room_master_table VALUES(42,'33cb52f22052c82dde80956f4dbd37bd')")
        execSQL("INSERT INTO notes VALUES('a','旧文\n#词',10,20,3)")
        execSQL("PRAGMA user_version = 1")
    }
    verifyV3ResetFromLegacy()
}

/** 验证任意旧版库文件打开后重建为干净 v3，包含全部多空间与同步表并可正常写入重开。 */
internal suspend fun NoteRepositoryContract.verifyV3ResetFromLegacy() {
    val created = Note("fresh-1", "重建后的笔记", 1000)
    open {
        assertEquals(emptyList(), observeTimeline().first())
        insert(created, listOf("工作"))
    }
    open {
        val saved = observeTimeline().first().single()
        assertEquals(created.body, saved.body)
        assertEquals(listOf("工作"), saved.tags.map { it.name })
    }
    raw {
        assertEquals(3L, scalar("PRAGMA user_version"))
        for (table in listOf(
            "notes",
            "tags",
            "note_tags",
            "sync_operations",
            "sync_tombstones",
            "merge_batches",
            "merge_items",
            "sync_cursors",
        )) {
            assertEquals(1L, scalar("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='$table'"), table)
        }
    }
}

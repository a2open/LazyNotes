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

// 早期 v1 开发库无迁移路径，沿用重建策略。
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
    verifyLegacyReset()
}

/** 验证旧开发库重建后包含全部多空间与同步表，并可正常写入重开。 */
internal suspend fun NoteRepositoryContract.verifyLegacyReset() {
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
        assertEquals(4L, scalar("PRAGMA user_version"))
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

/** v3 与 v4 仅标签索引不同。还原 v3 后重开，验证迁移保留关联、原操作 ID 和断点。 */
internal suspend fun NoteRepositoryContract.migrateTagIndex() {
    val space = NoteSpace.Account("migration")
    val cursor = SyncCursorEntity(space.spaceId, 5, "NOTE", "n", 10)
    lateinit var operations: List<SyncOperationEntity>
    openDatabase { db ->
        RoomNoteRepository(db, space).insert(Note("n", "未上传", 1), listOf("工作"))
        operations = RoomSyncRepository(db, space).listOperations()
        db.syncDao().upsertCursor(cursor)
    }
    raw {
        execSQL("DROP INDEX index_tags_space_id_name_key_id")
        execSQL("CREATE UNIQUE INDEX index_tags_space_id_name_key ON tags(space_id, name_key)")
        execSQL("UPDATE room_master_table SET identity_hash = '94f8ad0becbec3acfdb1e341f4ab245a' WHERE id = 42")
        execSQL("PRAGMA user_version = 3")
    }
    openDatabase { db ->
        val sync = RoomSyncRepository(db, space)
        val note = RoomNoteRepository(db, space).observeTimeline().first().single()
        assertEquals("未上传", note.body)
        assertEquals("工作", note.tags.single().name)
        assertEquals(operations, sync.listOperations())
        assertEquals(cursor, sync.loadCursor())
        db.noteDao().insertTag(TagEntity(space.spaceId, "other", "工作", "工作"))
    }
    raw { assertEquals(4L, scalar("PRAGMA user_version")) }
}

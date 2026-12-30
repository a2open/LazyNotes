package com.lazynotes.shared.notes

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlin.test.assertEquals

// DB09：仅检查最终列表无法发现重复解码，直接统计 Room 从游标读取正文的次数。
internal suspend fun NoteRepositoryContract.readBodyOnce() {
    val note = Note("long", "长正文".repeat(16000), 10)
    val names = List(20) { "标签$it" }
    // 直接构造历史超限记录，保留长正文与 20 个标签的读取压力。
    openDatabase { db ->
        val dao = db.noteDao()
        dao.insert(
            NoteEntity(
                GUEST_SPACE_ID,
                note.id,
                note.body,
                note.createdAtMs,
                note.updatedAtMs
            )
        )
        dao.attach(GUEST_SPACE_ID, note.id, names.map { TagChoice.New(it) })
    }
    val driver = BodyReadCounter()
    open(driver) {
        val saved = observeTimeline().first().single()
        assertEquals(note.body, saved.body)
        assertEquals(names, saved.tags.map { it.name })
        assertEquals(1, driver.reads.value)

        // 仅用一个标签命中时，仍应返回全部标签且顺序不变。
        val query = NoteQuery(tagIds = setOf(saved.tags.last().id))
        assertEquals(saved, search(query).first().single())
        assertEquals(2, driver.reads.value)
    }
}

private class BodyReadCounter(
    private val driver: SQLiteDriver = BundledSQLiteDriver(),
) : SQLiteDriver by driver {
    val reads = MutableStateFlow(0)

    override fun open(fileName: String): SQLiteConnection {
        val connection = driver.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement {
                val statement = connection.prepare(sql)
                return object : SQLiteStatement by statement {
                    override fun getText(index: Int): String {
                        if (statement.getColumnName(index) == "body") reads.update { it + 1 }
                        return statement.getText(index)
                    }
                }
            }
        }
    }
}

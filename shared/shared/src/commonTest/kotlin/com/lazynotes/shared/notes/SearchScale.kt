package com.lazynotes.shared.notes

import androidx.sqlite.execSQL
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.test.assertEquals
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

// 固定数据分布，只断言结果正确，耗时供同环境对照，不设跨设备阈值。
internal suspend fun NoteRepositoryContract.measureSearch() {
    open { assertEquals(emptyList(), observeTimeline().first()) }
    raw {
        execSQL("INSERT INTO tags(space_id, id, name, name_key, local_rev) VALUES ('$GUEST_SPACE_ID','a','工作','工作',1), ('$GUEST_SPACE_ID','b','灵感','灵感',1)")
    }
    for (size in listOf(1000, 10000)) {
        raw {
            execSQL("DELETE FROM note_tags")
            execSQL("DELETE FROM notes")
            execSQL(
                """WITH RECURSIVE seq(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM seq WHERE i < $size)
                INSERT INTO notes(space_id, id, body, created_at_ms, updated_at_ms, local_rev)
                SELECT '$GUEST_SPACE_ID', CAST(i AS TEXT), 'Bike ' || i, i, i, 1 FROM seq"""
            )
            execSQL("INSERT INTO note_tags(space_id, note_id, tag_id, position) SELECT '$GUEST_SPACE_ID', id,'a',0 FROM notes WHERE created_at_ms % 2 = 0")
            execSQL("INSERT INTO note_tags(space_id, note_id, tag_id, position) SELECT '$GUEST_SPACE_ID', id,'b',1 FROM notes WHERE created_at_ms % 5 = 0")
            // 与下方查询使用相同的两个标签占位符，避免把筛选值拼入生产 SQL。
            val sql = SEARCH_ROWS.replace(":ids", "?,?")
            prepare("EXPLAIN QUERY PLAN $sql").use {
                while (it.step()) println("检索计划 $size " + it.getText(3))
            }
        }
        open {
            val query = NoteQuery("bike", tagIds = setOf("a", "b"))
            val matched = measureTimedValue { search(query).first() }
            assertEquals(size / 10, matched.value.size)
            val all = measureTimedValue { search(NoteQuery()).first() }
            assertEquals(size, all.value.size)
            // 全部正文都含 Bike，按关键词分批查询应与无条件扫描完全一致。
            assertEquals(all.value, search(NoteQuery("bike")).first())
            // 逐条核对倒序、未分类及跨批次标签归属。
            all.value.forEachIndexed { index, note ->
                val id = size - index
                assertEquals(id.toString(), note.id)
                val expected = buildList {
                    if (id % 2 == 0) add("a")
                    if (id % 5 == 0) add("b")
                }
                assertEquals(expected, note.tags.map { it.id })
            }
            val cancellation = coroutineScope {
                val job = launch { search(NoteQuery()).collect {} }
                delay(5)
                measureTime { job.cancelAndJoin() }
            }
            println("检索规模 $size 组合首批 ${matched.duration} 全量首批 ${all.duration} 取消 $cancellation")
        }
    }
}

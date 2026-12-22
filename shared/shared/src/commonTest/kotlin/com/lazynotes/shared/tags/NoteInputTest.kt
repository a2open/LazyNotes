package com.lazynotes.shared.tags

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoteInputTest {
    // L01：组合字符、换行和连续旗帜按显示单元计数，不能按 UTF-16 长度截断。
    @Test fun countClusters() {
        for (unit in listOf("汉", "e\u0301", "👨‍👩‍👧‍👦", "🇨🇳", "👍🏽", " ", "\n", "\r\n", "क्ष")) {
            assertEquals(1, graphemeCount(unit), unit)
        }
        assertEquals(2, graphemeCount("🇨🇳🇫🇷"))
        assertEquals(5, graphemeCount("  字\n\t"))
        assertEquals(0, graphemeCount(""))
    }

    @Test fun bodyBoundary() {
        val base = "文".repeat(999)
        for (editing in listOf(true, false)) {
            for (size in 999..1001) {
                val status = TagInputRules.validate(base + "👩🏽‍💻".repeat(size - 999), editing)
                assertEquals(size, status.bodyCount)
                assertEquals(size <= 1000, status.canSubmit)
                assertEquals(if (size == 1001) 1 else 0, status.excess)
            }
        }
        val text = base + "文 #标签"
        assertTrue(TagInputRules.validate(text, false).canSubmit)
        assertEquals(4, TagInputRules.validate(text, true).excess)
    }

    @Test fun tagBoundary() {
        val nine = (1..9).joinToString(" ") { "#T$it" } + " #t1"
        assertTrue(TagInputRules.validate("正文 $nine", false).canSubmit)
        for (body in listOf("", "正文 ")) {
            val status = TagInputRules.validate("$body$nine #十", false)
            assertEquals(10, status.tagCount)
            assertTrue(status.tooManyTags)
            assertEquals(body.isNotEmpty(), status.hasBody)
            assertFalse(status.canSubmit)
        }
    }
}

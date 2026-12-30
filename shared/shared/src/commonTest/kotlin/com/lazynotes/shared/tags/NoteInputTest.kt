package com.lazynotes.shared.tags

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteInputTest {
    // 04.6a：与 syncPush 共用边界样例。不可见字符不能截断标签，也不能充当正文。
    @Test
    fun rejectInvisibleInput() {
        val spaces =
            "\t\n\u000B\u000C\r\u001C\u001D\u001E\u001F \u0085\u00A0\u1680\u2000\u200A\u2028\u2029\u202F\u205F\u3000"
        for (space in spaces) {
            for (editing in listOf(false, true)) {
                assertFalse(
                    TagInputRules.validate("$space", editing).canSubmit,
                    space.code.toString()
                )
                assertFalse(TagInputRules.validate("$space\uFEFF$space", editing).canSubmit)
            }
            assertEquals(TagNameError.InvalidCharacter, tagNameError("wo" + space + "rk"))
        }
        for (tag in listOf("\uFEFFwork", "wo\uFEFFrk", "work\uFEFF")) {
            val text = "正文 #正常 #$tag"
            assertNull(parseNewNote(text))
            assertFalse(TagInputRules.validate(text, false).canSubmit)
            assertTrue(TagInputRules.validate(text, true).canSubmit)
            assertEquals(TagNameError.InvalidCharacter, tagNameError(tag))
        }
        assertFalse(TagInputRules.hasNoteBody("\uFEFF #work"))
        assertTrue(TagInputRules.validate("文\uFEFF", false).canSubmit)
        assertEquals("Work", "\u0085Work\u001C".trimTagName())
    }

    // U+1ACF 在 Unicode 17 中属于组合符，旧版运行时会把它单独计数。
    @Test
    fun graphemeLimitMatchesCloud() {
        for (unit in listOf("e\u0301", "👨‍👩‍👧‍👦", "a\u1ACF")) {
            val body = "文".repeat(999) + unit
            assertTrue(TagInputRules.validate(body, false).canSubmit)
            assertFalse(TagInputRules.validate(body + "文", false).canSubmit)
        }
    }

    // L01：组合字符、换行和连续旗帜按显示单元计数，不能按 UTF-16 长度截断。
    @Test
    fun countClusters() {
        for (unit in listOf("汉", "e\u0301", "👨‍👩‍👧‍👦", "🇨🇳", "👍🏽", " ", "\n", "\r\n", "क्ष")) {
            assertEquals(1, graphemeCount(unit), unit)
        }
        assertEquals(2, graphemeCount("🇨🇳🇫🇷"))
        assertEquals(5, graphemeCount("  字\n\t"))
        assertEquals(0, graphemeCount(""))
    }

    @Test
    fun bodyBoundary() {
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

    @Test
    fun tagBoundary() {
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

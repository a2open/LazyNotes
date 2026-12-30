package com.lazynotes.shared.tags

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TagParserTest {
    // F01：同条去重，沿用首次拼写及出现顺序。
    @Test
    fun extractsOrderedNames() {
        checkInput("周末骑行 #户外 #灵感 #户外", "周末骑行", "户外", "灵感")
        checkInput("计划 #Work #work #WORK #É #é", "计划", "Work", "É")
        checkInput("#A #a 计划", "计划", "A")
    }

    // F02：仅移除独立标签及一个水平分隔符，保留原有排版。
    @Test
    fun preservesLiteralText() {
        for (body in listOf("C#", "#", "##", "abc#词", "  缩进\n\tC# #  ", "#，")) {
            checkInput(body, body)
        }
        checkInput("C# #代码，示例", "C#，示例", "代码")
        checkInput("标题\n#计划\t正文  #A", "标题\n正文 ", "计划", "A")
        checkInput("正文 #一#二", "正文#二", "一")
        checkInput("正文\r\n#一\r\n尾行", "正文\r\n\r\n尾行", "一")
        for (mark in "，。！？、,!?") checkInput("内容 #词$mark", "内容$mark", "词")
    }

    // F03：无有效正文时不生成提交内容。
    @Test
    fun rejectsEmptyBody() {
        for (input in listOf("", " \t\n", "#工作 #灵感", "  #A\n#b\t")) {
            assertNull(parseNewNote(input))
            assertEquals(false, TagInputRules.hasNoteBody(input))
        }
        assertEquals(true, TagInputRules.hasNoteBody("C#"))
        assertEquals(true, TagInputRules.hasNoteBody("周末骑行 #户外"))
        checkInput("计划 #A #a", "计划", "A")
    }

    @Test
    fun manualNamesShareTheSameKeyAndValidation() {
        assertEquals(TagNameError.Empty, tagNameError(" \t"))
        for (name in listOf("#词", "a b", "x\ny", "A，B", "a!")) {
            assertEquals(TagNameError.InvalidCharacter, tagNameError(name))
        }
        assertNull(tagNameError("  Work\t"))
        assertEquals(tagNameKey("  Work\t"), tagNameKey("WORK"))
        assertEquals(tagNameKey("É"), tagNameKey("é"))
        assertEquals(tagNameKey("Straße"), tagNameKey("STRAẞE"))
    }

    private fun checkInput(text: String, body: String, vararg names: String) {
        val parsed = assertNotNull(parseNewNote(text))
        assertEquals(body, parsed.body)
        assertEquals(names.toList(), parsed.tagNames)
    }
}

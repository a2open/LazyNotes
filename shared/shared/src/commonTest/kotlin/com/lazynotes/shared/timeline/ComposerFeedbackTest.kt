package com.lazynotes.shared.timeline

import kotlin.test.Test
import kotlin.test.assertEquals

class ComposerFeedbackTest {
    @Test
    fun invisibleInputShowsCorrectionWithoutTagsOnlyHint() {
        for (text in listOf("正文 #wo\uFEFFrk", "#wo\uFEFFrk")) {
            assertEquals(
                ComposerFeedback(true, false, false, "标签含不可见字符，请重新输入标签", true),
                composerFeedback(text, false),
            )
            assertEquals(composerFeedback("正文", true), composerFeedback(text, true))
        }
        for (editing in listOf(true, false)) {
            assertEquals(
                ComposerFeedback(true, false, false, "正文只有空白或不可见字符，请补充正文", true),
                composerFeedback(" \uFEFF\n", editing),
            )
        }
    }

    @Test
    fun ordinaryTypingKeepsFeedbackEqualUntilLimit() {
        val normal = composerFeedback("字", false)
        assertEquals(ComposerFeedback(true, true, false, null, false), normal)
        assertEquals(normal, composerFeedback("字".repeat(1000), false))
        assertEquals(
            ComposerFeedback(true, false, false, "1001/1000 字，超出 1 字", true),
            composerFeedback("字".repeat(1001), false),
        )
    }

    @Test
    fun emptyDraftHidesSendButEditingKeepsSaveDisabled() {
        assertEquals(
            ComposerFeedback(false, false, false, null, false),
            composerFeedback("  ", false)
        )
        assertEquals(ComposerFeedback(true, false, false, null, false), composerFeedback("", true))
    }

    @Test
    fun tagsAreLiteralOnlyWhenEditing() {
        assertEquals(
            ComposerFeedback(true, false, true, null, false),
            composerFeedback("#猫", false)
        )
        assertEquals(
            ComposerFeedback(true, true, false, null, false),
            composerFeedback("#猫", true)
        )
    }

    @Test
    fun validTagsHideCountUntilLimit() {
        assertEquals(
            ComposerFeedback(true, true, false, null, false),
            composerFeedback("正文 #Work #work #阅读", false),
        )
        val eightTags = (1..8).joinToString("") { " #标签$it" }
        assertEquals(
            ComposerFeedback(true, true, false, null, false),
            composerFeedback("正文$eightTags", false),
        )
        val nineTagsOnly = (1..9).joinToString(" ") { "#标签$it" }
        assertEquals(
            ComposerFeedback(true, false, true, "标签 9/9", false),
            composerFeedback(nineTagsOnly, false),
        )
    }

    @Test
    fun bodyAndTagLimitsAreReportedTogether() {
        val eightTags = (1..8).joinToString("") { " #标签$it" }
        val nineTags = "$eightTags #标签9"
        val text = "字".repeat(1000)
        assertEquals(
            ComposerFeedback(true, false, false, "1001/1000 字，超出 1 字", true),
            composerFeedback(text + "字" + eightTags, false),
        )
        assertEquals(
            ComposerFeedback(true, true, false, "标签 9/9", false),
            composerFeedback(text + nineTags, false),
        )
        assertEquals(
            ComposerFeedback(true, false, false, "1001/1000 字，超出 1 字 · 标签 9/9", true),
            composerFeedback(text + "字" + nineTags, false),
        )
        assertEquals(
            ComposerFeedback(
                true,
                false,
                false,
                "1001/1000 字，超出 1 字 · 标签 10/9，请移除多余标签",
                true
            ),
            composerFeedback(text + "字" + nineTags + " #标签10", false),
        )
    }
}

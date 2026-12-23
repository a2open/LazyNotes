package com.lazynotes.android.feature.timeline.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ComposerFeedbackTest {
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
        assertEquals(ComposerFeedback(false, false, false, null, false), composerFeedback("  ", false))
        assertEquals(ComposerFeedback(true, false, false, null, false), composerFeedback("", true))
    }

    @Test
    fun tagsAreLiteralOnlyWhenEditing() {
        assertEquals(ComposerFeedback(true, false, true, "标签 1/9", false), composerFeedback("#猫", false))
        assertEquals(ComposerFeedback(true, true, false, null, false), composerFeedback("#猫", true))
    }
}

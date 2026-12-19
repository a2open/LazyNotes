package com.lazynotes.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimelinePreviewTest {
    @Test
    fun guestPreviewHasStableIdentityAndContent() {
        val first = TimelinePreview.snapshot()
        val second = TimelinePreview.snapshot()
        assertEquals("懒人笔记", first.title)
        assertEquals("demo-001", first.noteId)
        assertEquals(first.noteId, second.noteId)
        assertTrue(first.text.isNotBlank())
        assertEquals(first.text, second.text)
    }
}

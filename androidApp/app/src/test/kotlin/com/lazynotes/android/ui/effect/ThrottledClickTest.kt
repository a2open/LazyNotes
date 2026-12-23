package com.lazynotes.android.ui.effect

import org.junit.Assert.assertEquals
import org.junit.Test

class ThrottledClickTest {
    @Test
    fun ignoredClicksDoNotExtendTheInterval() {
        var now = 0L
        val accepted = mutableListOf<Long>()
        val click = throttledClick(500L, { now }) { accepted.add(now) }

        for (time in listOf(0L, 0L, 499L, 500L, 501L, 1001L)) {
            now = time
            click()
        }

        assertEquals(listOf(0L, 500L, 1001L), accepted)
    }

    @Test
    fun independentCallbacksCanRunAtTheSameTime() {
        val accepted = mutableListOf<String>()
        val first = throttledClick(500L, { 0L }) { accepted.add("first") }
        val second = throttledClick(500L, { 0L }) { accepted.add("second") }

        first()
        second()
        first()

        assertEquals(listOf("first", "second"), accepted)
    }

    @Test
    fun zeroIntervalAllowsEveryClick() {
        var count = 0
        val click = throttledClick(0L, { 0L }) { count++ }
        repeat(2) { click() }
        assertEquals(2, count)
    }
}

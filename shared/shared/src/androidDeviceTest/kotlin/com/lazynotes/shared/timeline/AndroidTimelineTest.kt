package com.lazynotes.shared.timeline

import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

class AndroidTimelineTest {
    @Test fun ts13CollectorLifecycle() = runTest {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main.immediate) {
            val store = createTimelineStore(app, this)
            try {
                assertNull(store.state.first { !it.loading }.error)
                val first = mutableListOf<String>()
                val second = mutableListOf<String>()
                val old = launch { store.state.collect { first += it.input } }
                val active = launch { store.state.collect { second += it.input } }
                yield()
                old.cancelAndJoin()
                store.changeInput("新输入")
                yield()
                assertEquals(listOf(""), first)
                assertEquals(listOf("", "新输入"), second)
                active.cancelAndJoin()
                assertEquals("新输入", store.state.first().input)
            } finally {
                store.close()
            }
            store.changeInput("关闭后")
            assertEquals("新输入", store.snapshot.input)
        }
    }
}

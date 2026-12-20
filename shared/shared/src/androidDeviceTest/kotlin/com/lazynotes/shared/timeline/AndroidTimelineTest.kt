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
    // ts13：在真实 Android 主线程与数据库环境下验证 createTimelineStore 订阅隔离及关闭后的生命周期。
    @Test fun ts13CollectorLifecycle() = runTest {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main.immediate) {
            val store = createTimelineStore(app, this) {}
            try {
                assertNull(store.state.first { !it.loading }.error)
                val first = mutableListOf<String>()
                val second = mutableListOf<String>()
                val old = launch { store.state.collect { first += it.confirmation?.id.orEmpty() } }
                val active = launch { store.state.collect { second += it.confirmation?.id.orEmpty() } }
                yield()
                old.cancelAndJoin()
                store.requestDelete("test-id")
                yield()
                assertEquals(listOf(""), first)
                assertEquals(listOf("", "test-id"), second)
                active.cancelAndJoin()
                assertEquals("test-id", store.state.first().confirmation?.id)
            } finally {
                store.close()
            }
            store.dismiss()
            assertEquals("test-id", store.snapshot.confirmation?.id)
        }
    }
}

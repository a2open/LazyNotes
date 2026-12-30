package com.lazynotes.shared.timeline

import androidx.test.platform.app.InstrumentationRegistry
import com.lazynotes.shared.search.createSearchStore
import com.lazynotes.shared.tags.createNoteTagEditorStore
import com.lazynotes.shared.tags.createTagManagementStore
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
    // ST08：在主线程创建实际平台入口，取消原生收集后可继续订阅，无需写入正式笔记。
    @Test
    fun st08Sessions() = runTest {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main.immediate) {
            val search = createSearchStore(app, this)
            val management = createTagManagementStore(app, this)
            val editor = createNoteTagEditorStore(
                app,
                this,
                TimelinePreviewFixtures.populated().rows.first().id
            )
            try {
                assertEquals(false, management.state.first { !it.loading }.readFailed)
                assertEquals(false, editor.state.first { !it.loading }.readFailed)
                assertEquals(false, search.state.first { !it.loading }.readFailed)
                val observer = launch { search.state.collect {} }
                yield()
                observer.cancelAndJoin()
                search.updateKeyword("恢复订阅")
                assertEquals("恢复订阅", search.state.first { !it.loading }.keyword)
            } finally {
                editor.close()
                management.close()
                search.close()
            }
            search.reset()
            assertEquals("恢复订阅", search.state.value.keyword)
        }
    }

    // ts13：在真实 Android 主线程与数据库环境下验证 createTimelineStore 订阅隔离及关闭后的生命周期。
    @Test
    fun ts13CollectorLifecycle() = runTest {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main.immediate) {
            val store = createTimelineStore(app, this) {}
            try {
                assertNull(store.state.first { !it.loading }.error)
                val first = mutableListOf<String>()
                val second = mutableListOf<String>()
                val old = launch { store.state.collect { first += it.confirmation?.id.orEmpty() } }
                val active =
                    launch { store.state.collect { second += it.confirmation?.id.orEmpty() } }
                yield()
                old.cancelAndJoin()
                store.requestEdit("test-id", hasDraft = true)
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

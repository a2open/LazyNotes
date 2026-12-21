package com.lazynotes.shared.timeline

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidStateTest {
    // ts13：验证 Android StateFlow 多订阅者互不影响、重订阅可获得最新快照，且 close() 后不再响应修改。
    @Test fun ts13StateFlowCollectors() = runTest {
        val repository = FakeNotes()
        val store = TimelineStore(backgroundScope, { repository }, ::androidCalendar, {})
        repository.changes.emit(emptyList())
        store.state.first { !it.loading }
        val first = mutableListOf<String>()
        val second = mutableListOf<String>()
        fun subscribe(values: MutableList<String>) = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            store.state.collect { values += it.confirmation?.id.orEmpty() }
        }
        val old = subscribe(first)
        val active = subscribe(second)
        old.cancelAndJoin()
        store.requestEdit("test-id", hasDraft = true)
        yield()
        assertEquals(listOf(""), first)
        assertEquals(listOf("", "test-id"), second)
        active.cancelAndJoin()
        val resumed = subscribe(first)
        assertEquals("test-id", first.last())
        resumed.cancelAndJoin()
        store.close()
        store.dismiss()
        assertEquals("test-id", store.state.value.confirmation?.id)
    }
}

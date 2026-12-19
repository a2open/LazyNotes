package com.lazynotes.shared.timeline

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidStateTest {
    // ts13：验证 Android StateFlow 多订阅者互不影响、重订阅可获得最新快照，且 close() 后不再响应修改。
    @Test fun ts13StateFlowCollectors() = runTest {
        val repository = FakeNotes()
        val store = TimelineStore(backgroundScope, { repository }, ::androidCalendar)
        val first = mutableListOf<String>()
        val second = mutableListOf<String>()
        fun subscribe(values: MutableList<String>) = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            store.state.collect { values += it.input }
        }
        val old = subscribe(first)
        val active = subscribe(second)
        old.cancelAndJoin()
        store.changeInput("新内容")
        yield()
        assertEquals(listOf(""), first)
        assertEquals(listOf("", "新内容"), second)
        active.cancelAndJoin()
        val resumed = subscribe(first)
        assertEquals("新内容", first.last())
        resumed.cancelAndJoin()
        store.close()
        store.changeInput("已关闭")
        assertEquals("新内容", store.state.value.input)
    }
}

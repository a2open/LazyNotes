package com.lazynotes.shared.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** 用同步调度验证独立订阅和首帧回调的时序，无需启动 ArkUI。 */
class FlowSubscriptionTest {
    @Test
    fun nullableStateResumesWithOnlyTheLatestValue() = withScope { scope ->
        val states = MutableStateFlow<String?>(null)
        val values = mutableListOf<String?>()
        val subscription = states.observe(scope) { values += it }
        states.value = "已登录"
        subscription.cancel()
        subscription.cancel()
        assertEquals(0, states.subscriptionCount.value)
        states.value = "后台更新"
        states.value = null
        states.observe(scope) { values += it }
        assertEquals(listOf(null, "已登录", null), values)
    }

    @Test
    fun cancellingOuterSubscriptionKeepsNestedSubscriptionActive() = withScope { scope ->
        val first = MutableStateFlow(1)
        val second = MutableStateFlow("新订阅")
        val values = mutableListOf<String>()
        lateinit var replacement: FlowSubscription
        val original = first.observe(scope) { number ->
            values += number.toString()
            // 原订阅还没返回句柄时，首帧回调已创建了新订阅。
            replacement = second.observe(scope) { values += it }
        }
        assertEquals(1, first.subscriptionCount.value)
        original.cancel()
        assertEquals(0, first.subscriptionCount.value)
        assertEquals(1, second.subscriptionCount.value)
        first.value = 2
        second.value = "新值"
        replacement.cancel()
        assertEquals(0, second.subscriptionCount.value)
        assertEquals(listOf("1", "新订阅", "新值"), values)
    }

    @Test
    fun closingScopeDuringFirstCallbackCancelsCurrentCollector() = withScope { scope ->
        val states = MutableStateFlow(false)
        val values = mutableListOf<Boolean>()
        val handle = states.observe(scope) {
            values += it
            scope.cancel()
        }
        states.value = true
        assertEquals(listOf(false), values)
        assertEquals(0, states.subscriptionCount.value)
        handle.cancel()
    }

    @Test
    fun independentSubscriptionsEndWithTheirScope() = withScope { scope ->
        val states = MutableStateFlow(0)
        val values = mutableListOf<Int>()
        val first = states.observe(scope) { values += it }
        val second = states.observe(scope) { values += it }
        assertEquals(2, states.subscriptionCount.value)
        first.cancel()
        assertEquals(1, states.subscriptionCount.value)
        states.value = 1
        scope.cancel()
        states.value = 2
        states.observe(scope) { values += it }
        assertEquals(listOf(0, 0, 1), values)
        assertEquals(0, states.subscriptionCount.value)
        second.cancel()
    }

    private fun withScope(test: (CoroutineScope) -> Unit) {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            test(scope)
        } finally {
            scope.cancel()
        }
    }
}

@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** 时间线时间标签刷新、跨午夜调度、滚动定位与订阅生命周期测试。 */
class TimelineStoreLifecycleTest {
    // ST07：冷启动时用户定位优先，定位后触发短暂高亮，目标缺失时提示不存在。
    @Test
    fun st07ScrollSequence() = runTest {
        with(Fixture(this)) {
            store.locateNote(a.id)
            failRead()
            store.retryRead()
            show(a, b)
            assertEquals(a.id, state.scrollRequest?.id)
            store.acknowledgeScroll(a.id)
            assertEquals(a.id, state.highlightedId)
            advanceTimeBy(1501)
            assertNull(state.highlightedId)
            store.locateNote(b.id)
            show(a)
            assertNull(state.scrollRequest)
            assertEquals(TimelineError.MissingNote, state.error)
        }
    }

    // ts10：验证跨日标签（昨天/今天）与 5 分钟合并显示边界（正好 5 分钟隐藏，超时显示）。
    @Test
    fun ts10Boundary() {
        val notes = listOf(-60_000L, 60_000L, 360_000L, 660_001L)
            .map { Note("$it", "内容", it) }
        assertEquals(
            listOf("昨天 23:59", "00:01", null, "00:11"),
            calendar(0).rows(notes).map { it.timeLabel }
        )
    }

    // ts11：中间笔记删除导致间隔超过 5 分钟、跨天、换时区和跨年时需正确重算时间标签。
    @Test
    fun ts11TimeChange() = runTest {
        with(Fixture(this)) {
            val notes = listOf(600, 604, 608).map { Note("$it", "内容", it * 60000L) }
            show(*notes.toTypedArray())
            assertNull(state.rows[2].timeLabel)
            show(notes.first(), notes.last())
            assertEquals("10:08", state.rows[1].timeLabel)
            time = DAY
            store.refreshTime()
            assertEquals("昨天 10:08", state.rows[1].timeLabel)
            offset = 3600000L
            store.refreshTime()
            assertEquals("昨天 11:08", state.rows[1].timeLabel)
            assertEquals(
                "2025年12月31日 23:59",
                calendar(DAY).rows(listOf(Note("x", "x", -60000))).single().timeLabel
            )
        }
    }

    // ts11：跨午夜即使没有新笔记或数据推送，定时任务也应自动刷新时间标签。
    @Test
    fun ts11MidnightWithoutNewRows() = runTest {
        with(Fixture(this)) {
            show(a)
            assertEquals("00:00", state.rows[0].timeLabel)
            val remaining = DAY - time
            time = DAY
            testScheduler.advanceTimeBy(remaining)
            flush()
            assertEquals("昨天 00:00", state.rows[0].timeLabel)
        }
    }

    // 时区变化后只在新的本地午夜刷新，旧定时任务不能再次替换列表。
    @Test
    fun timeZoneChangeReplacesMidnightTask() = runTest {
        with(Fixture(this)) {
            show(a)
            val hour = 3_600_000L
            offset = hour
            store.refreshTime()
            flush()
            val untilMidnight = DAY - hour - time
            time = DAY - hour
            scope.advanceTimeBy(untilMidnight)
            flush()
            val refreshed = state.rows
            assertEquals("昨天 01:00", refreshed.single().timeLabel)
            time = DAY
            scope.advanceTimeBy(hour)
            flush()
            assertSame(refreshed, state.rows)
            // 下一天仍按新时区刷新，确保首次触发后任务没有结束。
            time = 2 * DAY - hour
            scope.advanceTimeBy(DAY - hour)
            flush()
            assertEquals("1月1日 01:00", state.rows.single().timeLabel)
        }
    }

    // 时间回拨后，新气泡插入历史记录之间，前后两条的时间头都需要重算。
    @Test
    fun clockRollbackRegroupsPendingRow() = runTest {
        with(Fixture(this)) {
            val later = Note("later", "原来的末条", 480_000L)
            show(a, later)
            assertEquals("00:08", state.rows.last().timeLabel)
            time = 240_000L
            repo.fails = true
            send("回拨后发送")
            val pending = repo.inserts.single()
            assertEquals(listOf(a.id, pending.id, later.id), state.rows.map { it.id })
            assertEquals(listOf("00:00", null, null), state.rows.map { it.timeLabel })
            assertEquals(pending.id, state.scrollRequest?.id)
            delete(pending.id)
            assertEquals("00:08", state.rows.last().timeLabel)
        }
    }

    // ts12：过期滚动目标的确认不应清掉更新后的目标，确认当前目标后不再重复触发。
    @Test
    fun ts12Scroll() = runTest {
        with(Fixture(this)) {
            show(a)
            assertEquals("A", state.scrollRequest?.id)
            val previous = state.scrollRequest!!.id
            send("B")
            val added = repo.inserts.single()
            show(a, added)
            store.acknowledgeScroll(previous)
            assertEquals(added.id, state.scrollRequest?.id)
            store.acknowledgeScroll(state.scrollRequest!!.id)
            val sub = scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                store.state.collect { assertNull(it.scrollRequest?.id) }
            }
            sub.cancel()
            assertNull(state.scrollRequest?.id)
        }
    }

    // ts13：重复取消一个订阅不影响另一个，重订阅立即收到当前快照，关闭后停止发布。
    @Test
    fun ts13Subscription() = runTest {
        with(Fixture(this)) {
            show(a)
            fun subscribe(seen: MutableList<String>) =
                scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                    store.state.collect { seen += it.confirmation?.id.orEmpty() }
                }

            val first = mutableListOf<String>()
            val second = mutableListOf<String>()
            val one = subscribe(first)
            val two = subscribe(second)
            assertEquals(listOf(""), first)
            one.cancel()
            one.cancel()
            store.requestEdit(a.id, hasDraft = true)
            flush()
            assertEquals(listOf(""), first)
            assertEquals(listOf("", a.id), second)
            two.cancel()
            val resumed = subscribe(first)
            assertEquals(listOf("", a.id), first)
            store.close()
            store.dismiss()
            flush()
            assertEquals(listOf("", a.id), first)
            assertEquals(a.id, store.state.value.confirmation?.id)
            assertEquals(0, repo.active)
            resumed.cancel()
        }
    }

    // ts13：写入过程中关闭 Store 时不产生错误状态，并完整取消仓储订阅。
    @Test
    fun ts13CloseDuringWrite() = runTest {
        with(Fixture(this)) {
            show(a)
            val gate = CompletableDeferred<Unit>()
            repo.gate = gate
            send("写入中")
            val seen = mutableListOf<TimelineState>()
            val sub = scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                store.state.collect { seen += it }
            }
            store.close()
            gate.complete(Unit)
            flush()
            assertEquals("", draft)
            assertNull(seen.single().error)
            assertEquals(0, repo.active)
            sub.cancel()
        }
    }

    // ts14：重建 Store 后应从仓储重新加载列表，且不保留旧实例的草稿、确认弹窗或编辑态。
    @Test
    fun ts14Recreate() = runTest {
        for (editing in listOf(true, false)) {
            with(Fixture(this)) {
                show(a, b)
                if (editing) edit("A")
                draft = "未保存"
                edit("B")
                assertEquals("B", state.confirmation?.id)
                store.close()
                val fresh = Fixture(scope, repo)
                flush()
                assertEquals(2, fresh.state.rows.size)
                assertEquals("", fresh.draft)
                assertTrue(fresh.replacements.isEmpty())
                assertNull(fresh.state.confirmation)
                assertNull(fresh.state.editingId)
                fresh.store.close()
            }
        }
    }

    @Test
    fun retrySyncForwardsWhileActiveAndStopsAfterClose() = runTest {
        var requests = 0
        val repo = FakeNotes()
        val store = TimelineStore(
            parent = backgroundScope,
            repository = { repo },
            calendarAt = { calendar(it) },
            replaceDraft = {},
            onRequestNoteSync = { requests++ },
        )
        store.retrySync()
        assertEquals(1, requests)
        store.close()
        store.retrySync()
        assertEquals(1, requests)
    }
}

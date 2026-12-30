@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

internal const val DAY = 86_400_000L
internal val a = Note("A", "周六", 0)
internal val b = Note("B", "第二条", 60_000)

// 固定日期从 2026-01-01 起算，跨年用前一天验证。
internal fun calendar(now: Long, offset: Long = 0): TimelineCalendar {
    val start = (now + offset).floorDiv(DAY) * DAY - offset
    return TimelineCalendar(start, start + DAY) { ms ->
        val day = (ms + offset).floorDiv(DAY).toInt()
        val minutes = (ms + offset).mod(DAY).toInt() / 60000
        if (day < 0) LocalStamp(2025, 12, 32 + day, minutes / 60, minutes % 60)
        else LocalStamp(2026, 1, 1 + day, minutes / 60, minutes % 60)
    }
}

internal class Fixture(val scope: TestScope, val repo: FakeNotes = FakeNotes()) {
    var time = 600_000L
    var offset = 0L
    private var next = 0

    // 模拟页面持有的原生草稿，记录 Store 主动发出的替换，包含相同正文的重载。
    var draft = ""
    val replacements = mutableListOf<String>()
    val store = TimelineStore(
        scope.backgroundScope, { repo }, { calendar(it, offset) },
        { draft = it; replacements += it }, { time }, { "id${++next}" }
    )

    fun edit(id: String) = store.requestEdit(id, hasDraft = draft.isNotEmpty())
    val state get() = store.snapshot
    fun flush() = scope.runCurrent()
    fun show(vararg notes: Note) {
        check(repo.changes.tryEmit(notes.toList()))
        flush()
    }

    fun failRead() {
        check(repo.changes.tryEmit(null))
        flush()
    }

    fun send(text: String) {
        draft = text
        store.submit(draft)
        flush()
    }

    fun delete(id: String) {
        store.requestDelete(id)
        flush()
    }
}

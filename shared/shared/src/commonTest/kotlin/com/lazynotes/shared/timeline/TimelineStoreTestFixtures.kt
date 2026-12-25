@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.NoteRepository
import com.lazynotes.shared.notes.Tag
import com.lazynotes.shared.notes.TagChoice
import com.lazynotes.shared.notes.TagResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

internal const val DAY = 86_400_000L
internal val a = Note("A", "周六", 0)
internal val b = Note("B", "第二条", 60_000)

// 查询通知和写入结果分别控制，测试不依赖真实数据库的调度顺序。
internal class FakeNotes : NoteRepository {
    val failedNotes = MutableStateFlow(emptySet<String>())
    override fun observeFailedNotes() = failedNotes
    val changes = MutableSharedFlow<List<Note>?>(replay = 1)
    val inserts = mutableListOf<Note>()
    val insertTags = mutableListOf<List<String>>()
    val edits = mutableListOf<Note>()
    val deletes = mutableListOf<String>()
    var active = 0
    var gate: CompletableDeferred<Unit>? = null
    var fails = false
    var found = true
    var noteTagsById: Map<String, List<Tag>?> = emptyMap()

    override fun observeTimeline() = flow {
        active++
        try {
            changes.collect { emit(checkNotNull(it)) }
        } finally {
            active--
        }
    }

    private suspend fun finish(): Boolean {
        gate?.await()
        check(!fails)
        return found
    }

    override suspend fun insert(note: Note, tagNames: List<String>) {
        insertTags.add(tagNames)
        inserts.add(note)
        finish()
    }

    override suspend fun noteTags(id: String): List<Tag>? = noteTagsById[id]

    override suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult =
        error("当前时间线不应修改标签")

    override suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean {
        edits.add(Note(id, body, 0, updatedAtMs))
        return finish()
    }

    override suspend fun delete(id: String): Boolean {
        deletes.add(id)
        return finish()
    }
}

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
    val store = TimelineStore(scope.backgroundScope, { repo }, { calendar(it, offset) },
        { draft = it; replacements += it }, { time }, { "id${++next}" })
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

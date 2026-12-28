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

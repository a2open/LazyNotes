package com.lazynotes.shared

import com.lazynotes.shared.notes.Note
import com.lazynotes.shared.notes.guestNotesRepository
import com.lazynotes.shared.tags.parseNewNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.cpf.kotlin.akinterop.annotation.KNExportFunction
import kotlin.time.Clock
import kotlin.uuid.Uuid

/** 为 ArkUI 验证页提供共享层标题，不访问数据库。 */
@KNExportFunction
fun previewTitle(): String = TimelinePreview.snapshot().title

/** 在 IO 线程写入游客笔记。无效输入返回空串，事务提交后才返回新 ID。 */
@KNExportFunction
suspend fun saveGuestNote(filesDir: String, input: String): String = withContext(Dispatchers.IO) {
    val parsed = parseNewNote(input) ?: return@withContext ""
    val note = Note(Uuid.random().toString(), parsed.body, Clock.System.now().toEpochMilliseconds())
    guestNotesRepository(filesDir).insert(note, parsed.tagNames)
    note.id
}

/** 在 IO 线程读取一次游客时间线。仅供小样本验证，按原顺序返回 ID 和正文的 JSON 数组。 */
@KNExportFunction
suspend fun readGuestNotes(filesDir: String): String = withContext(Dispatchers.IO) {
    val notes = guestNotesRepository(filesDir).observeTimeline().first()
    Json.encodeToString(notes.map { mapOf("id" to it.id, "body" to it.body) })
}

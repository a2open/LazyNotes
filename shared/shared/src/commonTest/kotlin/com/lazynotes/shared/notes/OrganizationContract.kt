package com.lazynotes.shared.notes

import com.lazynotes.shared.search.SearchCalendar
import com.lazynotes.shared.search.SearchStore
import com.lazynotes.shared.tags.NoteTagEditorStore
import com.lazynotes.shared.tags.TagManagementStore
import com.lazynotes.shared.timeline.LocalStamp
import com.lazynotes.shared.timeline.TimelineCalendar
import com.lazynotes.shared.timeline.TimelineStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// ST08：同一真实临时库中串联提交、补标签、检索、改名和定位，避免假仓储掩盖通知缺失。
internal suspend fun NoteRepositoryContract.organization(
    dispatcher: CoroutineDispatcher,
) = open {
    val repo = this
    val calendar = SearchCalendar(
        {
            TimelineCalendar(0, 86400000L) { LocalStamp(2026, 1, 1, 0, 0) }
        },
        { 0L }
    )
    withContext(dispatcher) {
        val timeline = TimelineStore(this, { repo }, calendar.calendarAt, {}, { 1L })
        val management = TagManagementStore(this) { repo }
        val lookup = SearchStore(this, { repo }, { repo }, calendar, null, { 1L })
        try {
            timeline.state.awaitStage("首页初次加载") { !it.loading }
            timeline.submit("Bike #Work #work")
            val row =
                timeline.state.awaitStage("提交并合并标签") { it.rows.singleOrNull()?.tags?.singleOrNull()?.id != null }.rows.single()
            assertEquals("Bike", row.body)
            val editor = NoteTagEditorStore(this, row.id, { repo }, { repo })
            try {
                editor.state.awaitStage("标签编辑器加载") { !it.loading }
                editor.addTag("灵感")
                editor.save()
                assertEquals(null, editor.state.awaitStage("保存标签") { !it.writing }.error)
            } finally {
                editor.close()
            }
            val both =
                lookup.state.awaitStage("检索页收到标签") { it.availableTags.size == 2 }.availableTags
            lookup.updateKeyword("bike")
            both.forEach { lookup.toggleTag(it.id) }
            val found = lookup.state.awaitStage("组合检索") { !it.loading }.results.single()
            assertEquals(row.id, found.id)
            val work =
                management.state.awaitStage("管理页收到标签") { it.tags.size == 2 }.tags.single { it.name == "Work" }
            management.requestRename(work.id)
            management.updateName("项目")
            management.confirmRename()
            val updated =
                lookup.state.awaitStage("改名后刷新检索结果") { it.results.singleOrNull()?.tags?.firstOrNull()?.name == "项目" }
            assertFalse(updated.readFailed)
            timeline.locateNote(found.id)
            timeline.acknowledgeScroll(timeline.snapshot.scrollRequest!!.id)
            assertEquals(row.id, timeline.snapshot.highlightedId)
        } finally {
            lookup.close()
            management.close()
            timeline.close()
        }
    }
}

private suspend fun <T : Any> StateFlow<T>.awaitStage(stage: String, ready: (T) -> Boolean): T =
    withTimeoutOrNull(10_000L) { first(ready) } ?: error("ST08 等待超时，阶段为 $stage")

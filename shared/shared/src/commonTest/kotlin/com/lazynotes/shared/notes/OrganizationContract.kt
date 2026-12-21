package com.lazynotes.shared.notes

import com.lazynotes.shared.search.SearchCalendar
import com.lazynotes.shared.search.SearchStore
import com.lazynotes.shared.tags.NoteTagEditorStore
import com.lazynotes.shared.tags.TagManagementStore
import com.lazynotes.shared.timeline.LocalStamp
import com.lazynotes.shared.timeline.TimelineCalendar
import com.lazynotes.shared.timeline.TimelineStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// ST08：同一真实临时库中串联提交、补标签、检索、改名和定位，避免假仓储掩盖通知缺失。
internal suspend fun NoteRepositoryContract.organization() = open {
    val repo = this
    val calendar = SearchCalendar({
        TimelineCalendar(0, 86400000L) { LocalStamp(2026, 1, 1, 0, 0) }
    }, { 0L })
    withContext(Dispatchers.Main.immediate) {
        val timeline = TimelineStore(this, { repo }, calendar.calendarAt, {}, { 1L })
        val management = TagManagementStore(this) { repo }
        val lookup = SearchStore(this, { repo }, { repo }, calendar, null, { 1L })
        try {
            timeline.state.first { !it.loading }
            timeline.submit("Bike #Work #work")
            val row = timeline.state.first { it.rows.singleOrNull()?.tags?.singleOrNull()?.id != null }.rows.single()
            assertEquals("Bike", row.body)
            val editor = NoteTagEditorStore(this, row, { repo }, { repo })
            try {
                editor.state.first { !it.loading }
                editor.addTag("灵感")
                editor.save()
                assertEquals(null, editor.state.first { !it.writing }.error)
            } finally {
                editor.close()
            }
            val both = lookup.state.first { it.tags.size == 2 }.tags
            lookup.updateKeyword("bike")
            both.forEach { lookup.toggleTag(it.id) }
            val found = lookup.state.first { !it.loading }.results.single()
            assertEquals(row.id, found.id)
            val work = management.state.first { it.tags.size == 2 }.tags.single { it.name == "Work" }
            management.requestRename(work.id)
            management.updateName("项目")
            management.confirm()
            val updated = lookup.state.first { it.results.singleOrNull()?.tags?.firstOrNull()?.name == "项目" }
            assertFalse(updated.readFailed)
            timeline.locateNote(found.id)
            timeline.acknowledgeScroll(timeline.snapshot.scrollRequest!!.sequence)
            assertEquals(row.id, timeline.snapshot.highlightedId)
        } finally {
            lookup.close()
            management.close()
            timeline.close()
        }
    }
}

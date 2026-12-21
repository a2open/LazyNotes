package com.lazynotes.android.feature.timeline.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.lazynotes.android.feature.timeline.TimelineActions
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.ScrollMode
import com.lazynotes.shared.timeline.ScrollRequest
import kotlinx.coroutines.flow.first

/** 按笔记 ID 保留行身份，将气泡操作转发给页面。 */
@Composable
internal fun TimelineList(
    rows: List<NoteRow>,
    editingId: String?,
    highlightedId: String?,
    canWrite: Boolean,
    listState: LazyListState,
    scrollRequest: ScrollRequest?,
    menuRowId: String?,
    onMenuChange: (String?) -> Unit,
    actions: TimelineActions,
) {
    TimelineScrollEffect(
        listState = listState,
        rows = rows,
        scrollRequest = scrollRequest,
        onAcknowledgeScroll = actions.onAcknowledgeScroll,
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
    ) {
        items(items = rows, key = { it.id }) { row ->
            NoteRowItem(
                row = row,
                isEditing = row.id == editingId,
                isHighlighted = row.id == highlightedId,
                menuExpanded = menuRowId == row.id,
                callbacks = NoteRowCallbacks(
                    onLongClick = { onMenuChange(row.id) },
                    onDismissMenu = { onMenuChange(null) },
                    onCopy = { actions.onCopyFullText(row.body) },
                    onEditOrRetry = if (!canWrite) null else ({
                        if (row.saveStatus == SaveStatus.Failed) actions.onRetrySave(row.id)
                        else actions.onRequestEdit(row.id)
                    }),
                    onEditTags = if (canWrite && row.canEditTags) ({ actions.onOpenTagEditor(row.id) }) else null,
                    onDelete = { actions.onRequestDelete(row.id) },
                    onTagClick = actions.onOpenTagSearch,
                ),
            )
        }
    }
}

@Composable
private fun TimelineScrollEffect(
    listState: LazyListState,
    rows: List<NoteRow>,
    scrollRequest: ScrollRequest?,
    onAcknowledgeScroll: (String) -> Unit,
) {
    val contextOffsetPx = with(LocalDensity.current) { 72.dp.roundToPx() }
    LaunchedEffect(scrollRequest, rows) {
        val request = scrollRequest ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.id == request.id }
        if (index < 0) return@LaunchedEffect

        when (request.mode) {
            ScrollMode.Locate -> {
                // 定位既有笔记时保留上方上下文并优先展示长文起始，发起定位后直接回执触发高亮。
                val offset = minOf(contextOffsetPx, listState.layoutInfo.viewportSize.height / 4)
                listState.scrollToItem(index, scrollOffset = -offset)
                onAcknowledgeScroll(request.id)
            }
            ScrollMode.Tail -> {
                listState.scrollToItem(index)
                // 发送或首屏定位滚过超出视口的部分，展示气泡行尾。
                fun remaining(): Int? {
                    val layout = listState.layoutInfo
                    val item = layout.visibleItemsInfo.firstOrNull { it.key == request.id } ?: return null
                    return item.offset + item.size - (layout.viewportEndOffset - layout.afterContentPadding)
                }
                val overflow = snapshotFlow { remaining() }.first { it != null } ?: return@LaunchedEffect
                if (overflow > 0) listState.scrollBy(overflow.toFloat())
                onAcknowledgeScroll(request.id)
            }
        }
    }
}

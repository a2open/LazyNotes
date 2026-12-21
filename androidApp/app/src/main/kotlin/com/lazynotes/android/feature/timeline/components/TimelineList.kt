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
import androidx.compose.ui.unit.dp
import com.lazynotes.android.feature.timeline.TimelineActions
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.ScrollRequest
import kotlinx.coroutines.flow.first

/** 按笔记 ID 保留行身份，将气泡操作转发给页面。 */
@Composable
internal fun TimelineList(
    rows: List<NoteRow>,
    editingId: String?,
    canWrite: Boolean,
    listState: LazyListState,
    scrollRequest: ScrollRequest?,
    menuRowId: String?,
    onMenuChange: (String?) -> Unit,
    actions: TimelineActions,
) {
    TimelineScrollEffect(listState, rows, scrollRequest, actions.onAcknowledgeScroll)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
    ) {
        items(items = rows, key = { it.id }) { row ->
            NoteRowItem(
                row = row,
                isEditing = row.id == editingId,
                menuExpanded = menuRowId == row.id,
                onLongClick = { onMenuChange(row.id) },
                onDismissMenu = { onMenuChange(null) },
                onCopy = { actions.onCopyFullText(row.body) },
                onEditOrRetry = if (!canWrite) null else ({
                    if (row.saveStatus == SaveStatus.Failed) actions.onRetrySave(row.id)
                    else actions.onRequestEdit(row.id)
                }),
                onDelete = { actions.onRequestDelete(row.id) },
            )
        }
    }
}

@Composable
private fun TimelineScrollEffect(
    listState: LazyListState,
    rows: List<NoteRow>,
    scrollRequest: ScrollRequest?,
    onAcknowledgeScroll: (Long) -> Unit,
) {
    // 滚动到 Store 指定的目标行；只有列表中已存在该 ID 时才滚动并回执。
    LaunchedEffect(scrollRequest?.sequence, rows) {
        val targetId = scrollRequest?.id ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.id == targetId }
        if (index < 0) return@LaunchedEffect
        listState.scrollToItem(index)

        // scrollToItem 只保证目标行顶端可见。长正文还需要滚过超出视口的部分。
        fun remaining(): Int? {
            val layout = listState.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == targetId } ?: return null
            return item.offset + item.size - (layout.viewportEndOffset - layout.afterContentPadding)
        }
        val overflow = snapshotFlow { remaining() }.first { it != null } ?: return@LaunchedEffect
        if (overflow > 0) listState.scrollBy(overflow.toFloat())
        if (remaining()?.let { it <= 0 } == true) onAcknowledgeScroll(scrollRequest.sequence)
    }
}
